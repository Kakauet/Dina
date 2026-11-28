package com.kakauet.dina.voice

import com.kakauet.dina.brain.BrainSpec
import com.kakauet.dina.brain.EngineExecutor
import com.kakauet.dina.brain.dina45.Dina45Brain
import com.kakauet.dina.core.ConversationController
import com.kakauet.dina.core.DinaStore
import com.kakauet.dina.core.TurnOrigin
import com.kakauet.dina.core.TurnOutcome
import com.kakauet.dina.dialog.Policies
import com.kakauet.dina.llm.TextGenerator
import com.kakauet.dina.tools.AlertKind
import com.kakauet.dina.tools.AlertScheduler
import com.kakauet.dina.tools.ToolEngine
import com.kakauet.dina.tools.ToolStore
import com.kakauet.dina.tools.ToolWorld
import com.kakauet.dina.tools.VolumeControl
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Runs the 12-phrase ablation latency benchmark (`.\dev.ps1 phone-latency`) directly on the phone
 * using the loaded [llm], [rawVoice] and an isolated in-memory [ToolEngine] (never touching user data).
 */
object DeviceLatencyBench {
    /** Same 12 phrases as the PC `LatencyRunTest` so device vs historical numbers line up 1:1. */
    val PHRASES = listOf(
        "pon un temporizador de cinco minutos para la pasta",
        "¿cuánto le queda?",
        "despiértame mañana a las siete y media",
        "añade leche, huevos y pan a la lista de la compra",
        "¿qué tengo en la lista?",
        "¿qué hora es?",
        "sube un poco el volumen",
        "pon un cronómetro",
        "¿cuánto es veintitrés por cuarenta y siete?",
        "cancela la alarma de mañana",
        "cuéntame un chiste",
        "gracias, Dina",
    )

    data class Preset(
        val tag: String,
        val label: String,
        val warm: Boolean = true,
        val stream: Boolean = true,
        val steps: Int = SupertonicVoice.DEFAULT_STEPS,
        val guided: Int = SupertonicVoice.ALL_GUIDED,
        val trim: Boolean = true,
        val firstChunk: Boolean = true,
        val cache: Boolean = false,
        val reps: Int = 2,
        val gapMs: Long = 1_500L,
    )

    data class StatsSnapshot(val ramMb: Double, val cpuTempC: Double?)

    data class AudioProbe(val initMs: Double, val startMs: Double, val endClock: String)

    data class Sample(
        val prompt: Double, val prefill: Double, val decode: Double, val engine: Double, val rest: Double,
        val turn: Double, val synthesis: Double, val total: Double, val prepare: Double,
        val reused: Int, val promptTokens: Int, val firstSentence: String, val audioSeconds: Double,
        val stages: SupertonicVoice.Stages?, val leadMs: Double, val audible: Double, val cached: Boolean,
    )

    data class PresetSummary(
        val preset: Preset,
        val sampleCount: Int,
        val promptP50: Double,
        val prefillP50: Double,
        val decodeP50: Double,
        val engineP50: Double,
        val restP50: Double,
        val turnP50: Double,
        val synthesisP50: Double,
        val durationEncoderP50: Double?,
        val estimatorP50: Double?,
        val vocoderP50: Double?,
        val totalP50: Double,
        val totalP95: Double,
        val leadP50: Double,
        val audibleP50: Double,
        val audibleP95: Double,
        val prepareP50: Double,
        val reusedPct: Int,
        val cacheHits: Int,
        val ramMb: Double,
        val tempStartC: Double?,
        val tempEndC: Double?,
        val audioProbe: AudioProbe?,
        val markdown: String,
    )

    data class SuiteResult(
        val device: String,
        val modelName: String,
        val quantization: String,
        val llmThreads: Int,
        val voiceThreads: Int,
        val presets: List<PresetSummary>,
        val summaryMarkdown: String,
        val summaryJson: String,
    )

    val CATALOG: Map<String, Preset> = listOf(
        Preset("unopt", "Sin optimizar", warm = false, stream = false, steps = 8, guided = 8, trim = false, firstChunk = false, cache = false),
        Preset("v23", "Estilo 2.3 (streaming)", warm = true, stream = true, steps = 8, guided = 8, trim = false, firstChunk = false, cache = false),
        Preset("v25", "Dina 2.5 (8 pasos)", warm = true, stream = true, steps = 8, guided = 8, trim = true, firstChunk = true, cache = false),
        Preset("v25-fast", "Dina 2.5 Rápida (4 pasos)", warm = true, stream = true, steps = 4, guided = 4, trim = true, firstChunk = true, cache = false),
        Preset("v25-cache", "Dina 2.5 caché", warm = true, stream = true, steps = 8, guided = 8, trim = true, firstChunk = true, cache = true),
        Preset("lite", "Dina Lite 2.5 (4 pasos)", warm = true, stream = true, steps = 4, guided = 4, trim = true, firstChunk = true, cache = false),
        Preset("lite-cache", "Dina Lite 2.5 caché", warm = true, stream = true, steps = 4, guided = 4, trim = true, firstChunk = true, cache = true),
    ).associateBy { it.tag }

    /** Parses a comma-separated spec (`suite=all|lite`, `presets=unopt,v25`, or custom flags like `warm=0,trim=0`). */
    fun parseSpec(spec: String): List<Preset> {
        val tokens = spec.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val options = mutableMapOf<String, String>()
        val bare = mutableListOf<String>()
        for (token in tokens) {
            if ('=' in token) options[token.substringBefore('=')] = token.substringAfter('=')
            else bare += token
        }
        val reps = options["reps"]?.toIntOrNull()?.coerceAtLeast(1) ?: 2
        val gapMs = options["gap_ms"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 1_500L

        val presetNames = options["presets"]?.split('+')?.map { it.trim() }?.filter { it.isNotEmpty() }
            ?: bare.takeIf { it.isNotEmpty() && it.all { name -> name in CATALOG } }
        val base = when {
            presetNames != null -> presetNames.map { CATALOG[it] ?: error("Preset desconocido: $it") }
            options["suite"] == "lite" -> listOf("lite", "lite-cache").map { CATALOG.getValue(it) }
            options.isEmpty() || options["suite"] == "all" -> listOf("unopt", "v23", "v25", "v25-fast", "v25-cache").map { CATALOG.getValue(it) }
            else -> {
                val steps = options["steps"]?.toIntOrNull() ?: SupertonicVoice.DEFAULT_STEPS
                listOf(
                    Preset(
                        tag = options["tag"] ?: "custom",
                        label = options["label"] ?: (options["tag"] ?: "Custom"),
                        warm = options["warm"] != "0",
                        stream = options["stream"] != "0",
                        steps = steps,
                        guided = options["guided"]?.toIntOrNull() ?: steps,
                        trim = options["trim"] != "0",
                        firstChunk = options["first_chunk"] != "0",
                        cache = options["cache"] == "1",
                    ),
                )
            }
        }
        return base.map { it.copy(reps = reps, gapMs = gapMs) }
    }

    suspend fun runSuite(
        spec: String,
        llm: TextGenerator,
        rawVoice: SpeechVoice,
        brainSpec: BrainSpec,
        device: String,
        llmThreads: Int,
        voiceThreads: Int,
        outDir: File? = null,
        readStats: () -> StatsSnapshot = { StatsSnapshot(0.0, null) },
        audioProbe: (suspend (SpeechAudio) -> AudioProbe?)? = null,
        onProgress: (String) -> Unit = {},
    ): SuiteResult {
        val presets = parseSpec(spec)
        val results = mutableListOf<PresetSummary>()
        val st = rawVoice as? SupertonicVoice
        val savedSteps = st?.steps
        val savedGuided = st?.guidedSteps
        try {
            for ((idx, preset) in presets.withIndex()) {
                onProgress("${idx + 1}/${presets.size} · ${preset.label}")
                val summary = runPreset(preset, llm, rawVoice, brainSpec, device, llmThreads, voiceThreads, readStats, audioProbe)
                results += summary
                outDir?.let { dir ->
                    dir.mkdirs()
                    File(dir, "${preset.tag}.md").writeText(summary.markdown, Charsets.UTF_8)
                }
            }
        } finally {
            if (st != null && savedSteps != null && savedGuided != null) {
                st.steps = savedSteps
                st.guidedSteps = savedGuided
            }
        }
        val summaryMd = formatSuiteMarkdown(device, brainSpec, llmThreads, voiceThreads, results)
        val summaryJson = formatSuiteJson(device, brainSpec, llmThreads, voiceThreads, results)
        outDir?.let { dir ->
            dir.mkdirs()
            File(dir, "summary.md").writeText(summaryMd, Charsets.UTF_8)
            File(dir, "summary.json").writeText(summaryJson, Charsets.UTF_8)
        }
        return SuiteResult(device, brainSpec.displayName, brainSpec.model.quantization, llmThreads, voiceThreads, results, summaryMd, summaryJson)
    }

    suspend fun runPreset(
        preset: Preset,
        llm: TextGenerator,
        rawVoice: SpeechVoice,
        brainSpec: BrainSpec,
        device: String,
        llmThreads: Int,
        voiceThreads: Int,
        readStats: () -> StatsSnapshot,
        audioProbe: (suspend (SpeechAudio) -> AudioProbe?)?,
    ): PresetSummary {
        (rawVoice as? SupertonicVoice)?.let { st ->
            st.steps = preset.steps
            st.guidedSteps = preset.guided
        }
        val voice = PolishedVoice(
            inner = rawVoice,
            trim = if (preset.trim) SilenceTrim.Config() else null,
            cache = if (preset.cache) LruSpeechCache() else null,
        )
        val planner = SpeechPlanner.Config(splitFirst = preset.firstChunk)
        val samples = mutableListOf<Sample>()
        var synthSeconds = 0.0
        var audioSeconds = 0.0
        var probeResult: AudioProbe? = null
        val startStats = readStats()

        repeat(preset.reps + 1) { rep ->
            val zone = ZoneId.of("Europe/Madrid")
            val epochMs = AtomicLong(LocalDateTime.of(2026, 10, 7, 9, 30).atZone(zone).toInstant().toEpochMilli())
            val tools = inMemoryEngine(epochMs, zone)
            val brain = Dina45Brain(llm, EngineExecutor(tools), Policies(), seed = 0L, prefillWhileSpeaking = preset.warm, spec = brainSpec)
            val store = DinaStore()
            val controller = ConversationController(store).also { it.attach(brain) }

            for (phrase in PHRASES) {
                epochMs.addAndGet(5_000L)
                if (preset.warm) controller.prepare()
                epochMs.addAndGet(600L)
                delay(300L)
                val transcriptNs = System.nanoTime()
                val outcome = controller.runTurn(phrase, TurnOrigin.VOICE)
                check(outcome is TurnOutcome.Answered) { "turn failed on '$phrase': $outcome" }
                val turnEndNs = System.nanoTime()

                val rtf = if (audioSeconds > 0.0) synthSeconds / audioSeconds else SpeechPlanner.DEFAULT_RTF
                val first = if (preset.stream) SpeechPlanner.plan(outcome.answer, rtf, planner).first().text else SpanishSpeech.expand(outcome.answer)
                val audio = voice.synthesize(first)
                val audioNs = System.nanoTime()
                if (!audio.cached) {
                    synthSeconds += audio.synthesisMs / 1000.0
                    audioSeconds += audio.durationSeconds
                }
                if (rep == 1 && probeResult == null && audioProbe != null) {
                    probeResult = audioProbe(audio)
                }
                if (preset.gapMs > 0L) delay(preset.gapMs)
                if (rep == 0) continue

                val m = store.metrics.value
                val leadMs = if (audio.cached || preset.trim) audio.trimmedLeadMs else SilenceTrim.leadingSilenceMs(audio.samples, audio.sampleRate)
                val total = (audioNs - transcriptNs) / 1e6
                samples += Sample(
                    prompt = m.sttFinalToPromptReadyMs ?: 0.0,
                    prefill = (m.tokenizationMs ?: 0.0) + (m.prefillMs ?: 0.0),
                    decode = m.decodeMs ?: 0.0,
                    engine = m.toolMs ?: 0.0,
                    rest = (m.turnWaitMs ?: 0.0) + (m.turnBookkeepingMs ?: 0.0),
                    turn = (turnEndNs - transcriptNs) / 1e6,
                    synthesis = (audioNs - turnEndNs) / 1e6,
                    total = total,
                    prepare = if (preset.warm) m.prepareMs ?: 0.0 else 0.0,
                    reused = m.reusedPromptTokens ?: 0,
                    promptTokens = m.promptTokens ?: 0,
                    firstSentence = first,
                    audioSeconds = audio.durationSeconds,
                    stages = audio.stages,
                    leadMs = leadMs,
                    audible = total + if (preset.trim) 0.0 else leadMs,
                    cached = audio.cached,
                )
            }
        }
        val endStats = readStats()
        val stages = samples.mapNotNull { it.stages }
        val promptSum = samples.sumOf { it.promptTokens }.coerceAtLeast(1)
        val reusedPct = (100.0 * samples.sumOf { it.reused } / promptSum).toInt()
        val markdown = formatPresetMarkdown(device, preset, brainSpec, llmThreads, voiceThreads, samples, startStats, endStats, probeResult)
        return PresetSummary(
            preset = preset,
            sampleCount = samples.size,
            promptP50 = median(samples.map { it.prompt }),
            prefillP50 = median(samples.map { it.prefill }),
            decodeP50 = median(samples.map { it.decode }),
            engineP50 = median(samples.map { it.engine }),
            restP50 = median(samples.map { it.rest }),
            turnP50 = median(samples.map { it.turn }),
            synthesisP50 = median(samples.map { it.synthesis }),
            durationEncoderP50 = stages.takeIf { it.isNotEmpty() }?.let { median(it.map { s -> s.durationMs + s.encoderMs }) },
            estimatorP50 = stages.takeIf { it.isNotEmpty() }?.let { median(it.map { s -> s.estimatorMs }) },
            vocoderP50 = stages.takeIf { it.isNotEmpty() }?.let { median(it.map { s -> s.vocoderMs }) },
            totalP50 = median(samples.map { it.total }),
            totalP95 = percentile(samples.map { it.total }, 0.95),
            leadP50 = median(samples.map { it.leadMs }),
            audibleP50 = median(samples.map { it.audible }),
            audibleP95 = percentile(samples.map { it.audible }, 0.95),
            prepareP50 = median(samples.map { it.prepare }),
            reusedPct = reusedPct,
            cacheHits = samples.count { it.cached },
            ramMb = endStats.ramMb,
            tempStartC = startStats.cpuTempC,
            tempEndC = endStats.cpuTempC,
            audioProbe = probeResult,
            markdown = markdown,
        )
    }

    private fun inMemoryEngine(clockMs: AtomicLong, zone: ZoneId): ToolEngine {
        val store = object : ToolStore {
            private var world: ToolWorld? = ToolWorld()
            override fun load() = world
            override fun save(world: ToolWorld) { this.world = world }
        }
        val alerts = object : AlertScheduler {
            override fun schedule(kind: AlertKind, id: String, atMs: Long, label: String?) = Unit
            override fun cancel(kind: AlertKind, id: String) = Unit
        }
        val volume = object : VolumeControl {
            private var pct = 50
            override fun percent() = pct
            override fun isMuted() = pct == 0
            override fun setPercent(percent: Int) { pct = percent.coerceIn(0, 100) }
        }
        return ToolEngine(store, alerts, volume, clock = { clockMs.get() }, zone = { zone })
    }

    private fun formatPresetMarkdown(
        device: String, preset: Preset, spec: BrainSpec, llmThreads: Int, voiceThreads: Int,
        s: List<Sample>, start: StatsSnapshot, end: StatsSnapshot, probe: AudioProbe?,
    ): String = buildString {
        val guidance = when {
            preset.guided >= preset.steps -> "guía completa"
            preset.guided <= 0 -> "sin guía"
            else -> "guía en los ${preset.guided} primeros pasos"
        }
        appendLine("# Latencia en $device: ${preset.tag} (${preset.label})")
        appendLine()
        appendLine(
            "${spec.displayName} (${spec.model.quantization}, $llmThreads hilos) · precalentado ${if (preset.warm) "sí" else "no"} · " +
                "voz desde ${if (preset.stream) "el primer trozo" else "la respuesta entera"} · Supertonic F2 ${preset.steps} pasos, $guidance, " +
                "$voiceThreads hilos · primer trozo corto ${if (preset.firstChunk) "sí" else "no"} · silencio recortado ${if (preset.trim) "sí" else "no"} · " +
                "caché ${if (preset.cache) "sí" else "no"}. ${s.size} turnos.",
        )
        appendLine()
        appendLine("| Tramo | p50 | media | p95 |")
        appendLine("|---|---:|---:|---:|")
        fun row(name: String, values: List<Double>) =
            appendLine("| $name | ${ms(median(values))} | ${ms(values.average())} | ${ms(percentile(values, 0.95))} |")
        row("Prompt", s.map { it.prompt })
        row("Prefill (tokenización + prompt)", s.map { it.prefill })
        row("Decodificación LLM", s.map { it.decode })
        row("Motor y respuesta", s.map { it.engine })
        row("Resto del turno", s.map { it.rest })
        row("**Turno** (transcripción → respuesta)", s.map { it.turn })
        row("Primera síntesis", s.map { it.synthesis })
        s.mapNotNull { it.stages }.takeIf { it.isNotEmpty() }?.let { st ->
            row("· duración + codificador de texto", st.map { it.durationMs + it.encoderMs })
            row("· estimador (los pasos)", st.map { it.estimatorMs })
            row("· vocoder", st.map { it.vocoderMs })
        }
        row("**Total** (→ primer audio entregado, sin AudioTrack)", s.map { it.total })
        row("Silencio inicial de la voz (${if (preset.trim) "recortado" else "se oye"})", s.map { it.leadMs })
        row("**Primer sonido audible** (total + silencio que se oye)", s.map { it.audible })
        row("Precalentado (fuera del camino)", s.map { it.prepare })
        appendLine()
        val promptTokensSum = s.sumOf { it.promptTokens }.coerceAtLeast(1)
        appendLine("Prompt reutilizado de la caché: ${"%.0f".format(Locale.US, 100.0 * s.sumOf { it.reused } / promptTokensSum)} % · aciertos de caché TTS: ${s.count { it.cached }}/${s.size}.")
        appendLine("PSS RAM: ${"%.0f".format(Locale.US, end.ramMb)} MB" +
            (if (start.cpuTempC != null && end.cpuTempC != null) " · Temp CPU: ${"%.1f".format(Locale.US, start.cpuTempC)} → ${"%.1f".format(Locale.US, end.cpuTempC)} °C" else "") +
            (probe?.let { " · AudioTrack init ${ms(it.initMs)} / arranque ${ms(it.startMs)} (${it.endClock})" } ?: "") + ".")
        appendLine()
        appendLine("| Primer trozo | prefill | decod. | síntesis | total | audible |")
        appendLine("|---|---:|---:|---:|---:|---:|")
        s.take(PHRASES.size).forEach {
            appendLine("| ${it.firstSentence.replace("|", "/")} | ${ms(it.prefill)} | ${ms(it.decode)} | ${ms(it.synthesis)} | ${ms(it.total)} | ${ms(it.audible)} |")
        }
    }

    private fun formatSuiteMarkdown(device: String, spec: BrainSpec, llmThreads: Int, voiceThreads: Int, results: List<PresetSummary>): String = buildString {
        appendLine("# Resumen de latencia en $device")
        appendLine()
        appendLine("${spec.displayName} (${spec.model.quantization}, LLM $llmThreads hilos, TTS $voiceThreads hilos)")
        appendLine()
        appendLine("| Preset | Prefill | Decod. | Síntesis | Silencio | Primer sonido (p50) | p95 | Caché TTS | AudioTrack | PSS |")
        appendLine("|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|")
        for (r in results) {
            val lead = if (r.preset.trim) "0 ms (−${ms(r.leadP50)})" else ms(r.leadP50)
            val probe = r.audioProbe?.let { ms(it.startMs) } ?: "–"
            appendLine("| ${r.preset.label} (`${r.preset.tag}`) | ${ms(r.prefillP50)} | ${ms(r.decodeP50)} | ${ms(r.synthesisP50)} | $lead | **${ms(r.audibleP50)}** | ${ms(r.audibleP95)} | ${r.cacheHits}/${r.sampleCount} | $probe | ${"%.0f".format(Locale.US, r.ramMb)} MB |")
        }
    }

    private fun formatSuiteJson(device: String, spec: BrainSpec, llmThreads: Int, voiceThreads: Int, results: List<PresetSummary>): String {
        val root = JSONObject()
            .put("device", device)
            .put("model", spec.displayName)
            .put("quantization", spec.model.quantization)
            .put("llmThreads", llmThreads)
            .put("voiceThreads", voiceThreads)
        val arr = JSONArray()
        for (r in results) {
            val obj = JSONObject()
                .put("tag", r.preset.tag)
                .put("label", r.preset.label)
                .put("warm", r.preset.warm)
                .put("stream", r.preset.stream)
                .put("steps", r.preset.steps)
                .put("guided", r.preset.guided)
                .put("trim", r.preset.trim)
                .put("firstChunk", r.preset.firstChunk)
                .put("cache", r.preset.cache)
                .put("turns", r.sampleCount)
                .put("promptP50", r.promptP50)
                .put("prefillP50", r.prefillP50)
                .put("decodeP50", r.decodeP50)
                .put("engineP50", r.engineP50)
                .put("restP50", r.restP50)
                .put("turnP50", r.turnP50)
                .put("synthesisP50", r.synthesisP50)
                .put("totalP50", r.totalP50)
                .put("totalP95", r.totalP95)
                .put("leadP50", r.leadP50)
                .put("audibleP50", r.audibleP50)
                .put("audibleP95", r.audibleP95)
                .put("prepareP50", r.prepareP50)
                .put("reusedPct", r.reusedPct)
                .put("cacheHits", r.cacheHits)
                .put("ramMb", r.ramMb)
            r.durationEncoderP50?.let { obj.put("durationEncoderP50", it) }
            r.estimatorP50?.let { obj.put("estimatorP50", it) }
            r.vocoderP50?.let { obj.put("vocoderP50", it) }
            r.tempStartC?.let { obj.put("tempStartC", it) }
            r.tempEndC?.let { obj.put("tempEndC", it) }
            r.audioProbe?.let {
                obj.put("audioInitMs", it.initMs)
                obj.put("audioStartMs", it.startMs)
                obj.put("audioEndClock", it.endClock)
            }
            arr.put(obj)
        }
        return root.put("presets", arr).toString(2)
    }

    /** Plays [audio] silently (`volume = 0`) through a fresh [AudioOutput] to measure HAL startup + end clock. */
    suspend fun measureAudioProbe(audio: SpeechAudio): AudioProbe? {
        if (audio.samples.isEmpty()) return null
        val output = AudioOutput()
        return try {
            val ch = Channel<SpeechAudio>(1)
            ch.trySend(audio.copy(pauseAfterMs = 0))
            ch.close()
            val played = output.play(ch, volume = 0f) ?: return null
            AudioProbe(
                initMs = played.initMs,
                startMs = (played.firstAudioNs - played.firstReadyNs) / 1_000_000.0,
                endClock = played.endClock,
            )
        } finally {
            output.close()
        }
    }

    private fun ms(value: Double) = "%.0f ms".format(Locale.US, value)

    internal fun median(values: List<Double>) = percentile(values, 0.5)

    internal fun percentile(values: List<Double>, p: Double): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        return sorted[((sorted.size - 1) * p).toInt()]
    }
}
