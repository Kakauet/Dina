"""Rate-limited Gemini API runner for `[gemma]` tasks in data/batches/<batch>/ (stdlib only).

Reads pending `in-NN.txt` files assigned to `runner == "gemma"` in `reparto.txt` across
`gen-ayuda`, `rt-ayuda`, `juez-ayuda` and `juez-respuestas-ayuda`, calls Google AI Studio
(`gemma-4-31b-it` / `gemma-4-26b-a4b-it`) respecting independent per-model RPM and input TPM limits,
strips thinking parts (`thought: true`), and writes `out-NN.txt` with `modelo: <name>`.

Only synthetic prompts (`in-NN.txt`) are sent; nothing in `benchmark/` is ever read or sent.
"""
from __future__ import annotations

import argparse
import collections
from concurrent.futures import ThreadPoolExecutor
import json
import os
from pathlib import Path
import re
import sys
import threading
import time
import urllib.error
import urllib.request

ROOT = Path(__file__).resolve().parents[2]
BATCHES = ROOT / "data" / "batches"
STAGES = ("gen-ayuda", "rt-ayuda", "juez-ayuda", "juez-respuestas-ayuda")

API_MODELS = {
    "gemma-31b": "gemma-4-31b-it",
    "gemma-26b": "gemma-4-26b-a4b-it",
}
ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/{api_model}:generateContent"


def resolve_api_key() -> str | None:
    """Looks up GEMINI_API_KEY / GOOGLE_API_KEY in env, ~/.dina/gemini.key, or git-ignored .env."""
    for var in ("GEMINI_API_KEY", "GOOGLE_API_KEY"):
        val = os.environ.get(var, "").strip()
        if val:
            return val
    key_file = Path.home() / ".dina" / "gemini.key"
    if key_file.exists():
        val = key_file.read_text(encoding="utf-8").strip()
        if val:
            return val
    env_file = ROOT / ".env"
    if env_file.exists():
        for raw in env_file.read_text(encoding="utf-8").splitlines():
            line = raw.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            k, _, v = line.partition("=")
            if k.strip() in ("GEMINI_API_KEY", "GOOGLE_API_KEY"):
                val = v.strip().strip("'\"")
                if val:
                    return val
    return None


def estimate_tokens(text: str) -> int:
    """Conservative input-token estimate for Spanish text (ceil(chars / 3))."""
    return max(1, (len(text) + 2) // 3)


def parse_reparto(folder: Path) -> dict[str, tuple[str, str, str]]:
    """Returns num -> (model, effort, runner) from reparto.txt."""
    path = folder / "reparto.txt"
    if not path.exists():
        return {}
    out = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        parts = line.split()
        if len(parts) >= 4 and parts[0].startswith("in-") and parts[0].endswith(".txt"):
            out[parts[0][3:-4]] = (parts[1], parts[2], parts[3])
    return out


def already_written(out_path: Path, expected_model: str) -> bool:
    """True when out-NN.txt exists and starts with `modelo: <expected_model>`."""
    if not out_path.exists():
        return False
    first = out_path.read_text(encoding="utf-8").splitlines()[:1]
    if not first:
        return False
    m = re.match(r"^\s*modelo:\s*([\w.-]+)\s*$", first[0])
    return bool(m and m.group(1).lower() == expected_model.lower())


def collect_tasks(batch_dir: Path, stages: tuple[str, ...] = STAGES, force: bool = False) -> list[dict]:
    """Lists pending `[gemma]` files across requested helper folders."""
    tasks = []
    for stage in stages:
        folder = batch_dir / stage
        if not folder.exists():
            continue
        plan = parse_reparto(folder)
        for in_path in sorted(folder.glob("in-*.txt")):
            num = in_path.stem[3:]
            model, effort, runner = plan.get(num, ("", "", ""))
            if runner != "gemma" or model not in API_MODELS:
                continue
            out_path = folder / f"out-{num}.txt"
            merged_path = folder / f"out-{num}.merged"
            if merged_path.exists() or (not force and already_written(out_path, model)):
                continue
            prompt = in_path.read_text(encoding="utf-8")
            tasks.append({
                "stage": stage,
                "num": num,
                "model": model,
                "api_model": API_MODELS[model],
                "effort": effort,
                "in_path": in_path,
                "out_path": out_path,
                "prompt": prompt,
                "est_tokens": estimate_tokens(prompt),
            })
    return tasks


def strip_fences(text: str) -> str:
    """Removes an outer markdown fence if the model wrapped the answer."""
    lines = text.strip().splitlines()
    if len(lines) >= 2 and lines[0].lstrip().startswith("```") and lines[-1].strip() == "```":
        return "\n".join(lines[1:-1]).strip()
    return text.strip()


def extract_answer(response_json: dict, model: str) -> str:
    """Extracts non-thought text parts and prepends the canonical `modelo: <model>` header."""
    candidates = response_json.get("candidates") or []
    if not candidates:
        raise ValueError(f"Respuesta vacía sin candidatos: {response_json}")
    parts = (candidates[0].get("content") or {}).get("parts") or []
    visible = [p["text"] for p in parts if not p.get("thought") and isinstance(p.get("text"), str)]
    body = strip_fences("\n".join(visible))
    body_lines = body.splitlines()
    if body_lines and re.match(r"^\s*modelo:\s*[\w.-]+\s*$", body_lines[0], flags=re.IGNORECASE):
        body = "\n".join(body_lines[1:]).lstrip("\n")
    body = body.strip()
    if not body:
        raise ValueError("Respuesta sin contenido visible fuera de <thought>")
    return f"modelo: {model}\n{body}\n"


def valid_body(stage: str, full_output: str) -> bool:
    """Quick structural sanity check so truncated/garbled replies can be retried."""
    body = "\n".join(full_output.splitlines()[1:]).strip()
    if not body:
        return False
    if stage == "gen-ayuda":
        return bool(re.search(r"^\s*#+\s*1\s*$", body, flags=re.M))
    if stage == "rt-ayuda":
        return bool(re.search(r"^\s*(?:#+\s*)?1\b", body, flags=re.M))
    return bool(re.search(r"^\s*\d+\s*[:.)-]\s*[123xX]\b", body, flags=re.M))


class SlidingLimiter:
    """Per-model 60-second sliding-window limiter for RPM and input TPM."""

    def __init__(self, max_rpm: int, max_tpm: int, clock=time.monotonic, sleeper=time.sleep):
        self.max_rpm = max_rpm
        self.max_tpm = max_tpm
        self.clock = clock
        self.sleeper = sleeper
        self.events: collections.deque[list[float | int]] = collections.deque()
        self.lock = threading.Lock()

    def acquire(self, est_tokens: int) -> list[float | int]:
        while True:
            wait = 0.0
            with self.lock:
                now = self.clock()
                while self.events and now - float(self.events[0][0]) >= 60.5:
                    self.events.popleft()
                used_tpm = sum(int(e[1]) for e in self.events)
                over_rpm = len(self.events) >= self.max_rpm
                over_tpm = self.events and (used_tpm + est_tokens > self.max_tpm)
                if not over_rpm and not over_tpm:
                    entry: list[float | int] = [now, est_tokens]
                    self.events.append(entry)
                    return entry
                oldest = float(self.events[0][0])
                wait = max(0.5, 60.6 - (now - oldest))
            self.sleeper(wait)

    def adjust(self, entry: list[float | int], actual_prompt_tokens: int | None) -> None:
        if actual_prompt_tokens and actual_prompt_tokens > 0:
            with self.lock:
                entry[1] = int(actual_prompt_tokens)


def build_payload(prompt: str, stage: str, effort: str, temp_bump: float = 0.0, use_thinking: bool = True) -> dict:
    temperature = (0.85 if stage == "gen-ayuda" else 0.1) + temp_bump
    gen_cfg: dict = {"temperature": min(1.2, temperature)}
    if use_thinking:
        level = "HIGH" if effort.lower() == "high" else "MINIMAL"
        gen_cfg["thinkingConfig"] = {"thinkingLevel": level}
    return {
        "contents": [{"role": "user", "parts": [{"text": prompt}]}],
        "generationConfig": gen_cfg,
    }


def call_gemini(api_key: str, api_model: str, payload: dict, timeout: int = 120) -> dict:
    url = ENDPOINT.format(api_model=api_model)
    req = urllib.request.Request(
        url,
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json", "x-goog-api-key": api_key},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return json.loads(resp.read().decode("utf-8"))


def run_task(task: dict, api_key: str, limiter: SlidingLimiter) -> tuple[bool, str]:
    use_thinking = True
    temp_bump = 0.0
    for attempt in range(1, 6):
        entry = limiter.acquire(task["est_tokens"])
        payload = build_payload(task["prompt"], task["stage"], task["effort"], temp_bump, use_thinking)
        try:
            resp = call_gemini(api_key, task["api_model"], payload)
            actual = (resp.get("usageMetadata") or {}).get("promptTokenCount")
            limiter.adjust(entry, actual)
            out_text = extract_answer(resp, task["model"])
            if not valid_body(task["stage"], out_text):
                temp_bump += 0.15
                if attempt == 5:
                    return False, f"{task['stage']}/out-{task['num']}.txt: formato inesperado"
                continue
            task["out_path"].write_text(out_text, encoding="utf-8")
            return True, f"{task['stage']}/out-{task['num']}.txt ({task['model']}, in={actual or task['est_tokens']} tok)"
        except urllib.error.HTTPError as e:
            body = e.read().decode("utf-8", errors="replace")
            if e.code == 400 and use_thinking and "thinking" in body.lower():
                use_thinking = False
                continue
            if e.code == 429 and attempt < 5:
                retry_after = e.headers.get("Retry-After") if e.headers else None
                delay = float(retry_after) if retry_after and retry_after.isdigit() else min(65.0, 15.0 * attempt)
                time.sleep(delay)
                continue
            if e.code in (500, 502, 503, 504) and attempt < 3:
                time.sleep(5.0 * attempt)
                continue
            return False, f"{task['stage']}/out-{task['num']}.txt: HTTP {e.code} {body[:200]}"
        except Exception as exc:
            if attempt < 4:
                time.sleep(5.0 * attempt)
                continue
            return False, f"{task['stage']}/out-{task['num']}.txt: {exc}"
    return False, f"{task['stage']}/out-{task['num']}.txt: reintentos agotados"


def main() -> None:
    parser = argparse.ArgumentParser(description="Ejecuta archivos [gemma] de reparto.txt respetando RPM y TPM por modelo.")
    parser.add_argument("--batch", required=True, help="Nombre del lote en data/batches/")
    parser.add_argument("--stage", choices=STAGES, help="Solo esta carpeta (por defecto todas las pendientes)")
    parser.add_argument("--rpm", type=int, default=24, help="Tope seguro de RPM por modelo (límite Google AI Studio: 30)")
    parser.add_argument("--tpm", type=int, default=13500, help="Tope seguro de TPM de entrada por modelo (límite: ~15K)")
    parser.add_argument("--force", action="store_true", help="Rehacer también los out-NN.txt ya escritos")
    parser.add_argument("--dry-run", action="store_true", help="Muestra pendientes y tokens estimados sin llamar a la API")
    args = parser.parse_args()

    batch_dir = BATCHES / args.batch
    if not batch_dir.exists():
        sys.exit(f"No existe el lote: {batch_dir}")

    stages = (args.stage,) if args.stage else STAGES
    tasks = collect_tasks(batch_dir, stages, force=args.force)
    if not tasks:
        print("OK no hay archivos [gemma] pendientes.")
        return

    by_model = collections.defaultdict(list)
    for t in tasks:
        by_model[t["model"]].append(t)

    for model, items in sorted(by_model.items()):
        tot_tok = sum(t["est_tokens"] for t in items)
        est_min = max(tot_tok / max(1, args.tpm), len(items) / max(1, args.rpm))
        print(f"  {model} ({API_MODELS[model]}): {len(items)} archivos, ~{tot_tok:,} tokens entrada (~{est_min:.1f} min a {args.tpm} TPM)")

    if args.dry_run:
        return

    api_key = resolve_api_key()
    if not api_key:
        sys.exit(
            "Falta la clave de Google AI Studio. Guárdala FUERA del repo (no la pegues ni hagas commit):\n"
            "  PowerShell: New-Item -ItemType Directory -Force \"$HOME\\.dina\" | Out-Null; "
            "Set-Content \"$HOME\\.dina\\gemini.key\" \"TU_CLAVE\"\n"
            "  o temporal en sesión: $env:GEMINI_API_KEY=\"TU_CLAVE\""
        )

    def run_model_queue(model: str, items: list[dict]) -> tuple[int, list[str]]:
        limiter = SlidingLimiter(args.rpm, args.tpm)
        done = 0
        errors = []
        for idx, task in enumerate(items, 1):
            ok, msg = run_task(task, api_key, limiter)
            if ok:
                done += 1
                print(f"  [{done}/{len(items)}] {msg}", flush=True)
            else:
                errors.append(msg)
                print(f"  ERROR [{idx}/{len(items)}] {msg}", flush=True)
        return done, errors

    total_done = 0
    all_errors: list[str] = []
    with ThreadPoolExecutor(max_workers=len(by_model)) as pool:
        futures = [pool.submit(run_model_queue, model, items) for model, items in sorted(by_model.items())]
        for fut in futures:
            done, errors = fut.result()
            total_done += done
            all_errors.extend(errors)

    print(f"Gemma completados: {total_done}/{len(tasks)} archivos ({len(all_errors)} errores).")
    if all_errors:
        sys.exit(1)


if __name__ == "__main__":
    main()
