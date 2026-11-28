# Dina

*Offline Spanish voice assistant for Android. A LoRA fine-tune of LFM2.5 (1.2B or 350M, llama.cpp)
maps each utterance to typed actions; a deterministic Kotlin engine resolves references, executes
them and builds every spoken fact from the real result. The app has no internet permission.
Dina 4.6 scores 92.1 % on RW2 (92.9 % on RW2 v2.1) and 92 % on a blind test, with zero false
claims (Dina Lite 350M: 88.2 % / 88 %). The rest of this README is in Spanish.*

Asistente de voz en español para Android que se ejecuta **100 % en el dispositivo**: *wake word*
(«Dina»), reconocimiento de voz (STT), un LLM de 1.2B parámetros (350M en **Dina Lite**) que
interpreta cada frase y síntesis de voz (TTS). La app no declara el permiso de Internet. Proyecto
personal, desarrollado y probado en un Galaxy S24 Ultra (y compatibilidad de páginas de 16 KB y
ONNX Runtime 1.24.3 verificada también en un Galaxy S26 Ultra).

<p align="center">
  <img src="docs/img/voz.png" width="250" alt="Pantalla de voz de Dina 2.5: Brote hablando, conversación y tarjeta de temporizador activo">
  <img src="docs/img/texto.png" width="250" alt="Modo chat de Dina 2.5 con conversación multiturno y widget interactivo">
  <img src="docs/img/mis-cosas.png" width="250" alt="Mis cosas: temporizadores en marcha, avisando y en pausa">
</p>

## Funciones

| Herramienta | Ejemplos |
|---|---|
| Alarmas | «despiértame a las siete los días laborables» · «apaga la del gimnasio» |
| Temporizadores | «diez minutos para la pasta» · «añádele dos minutos» |
| Cronómetros | «empieza a cronometrar» · «¿cuánto llevo?» |
| Lista de la compra | «apunta leche y dos docenas de huevos» · «ya tengo el pan» |
| Volumen | «baja el volumen» · «silencio» |
| Hora y fecha | «¿qué hora es en Tokio?» · «¿cuántos días faltan para Navidad?» |
| Cálculo | «¿cuánto es diecisiete por veintitrés?» |
| Conversiones | «¿cuántas millas son diez kilómetros?» · «¿cuántos gramos son dos tazas de harina?» |
| Charla | «cuéntame un chiste» · «dime una curiosidad» |

Las conversiones cubren longitud, masa, volumen, temperatura, velocidad, superficie y tiempo, más
medidas de cocina a gramos según el ingrediente. El modelo extrae cantidad y unidades; el cálculo es
determinista. El diálogo es multiturno: resuelve referencias («esa», «la primera»), acepta
correcciones, pide los datos que faltan, retoma lo pendiente y permite deshacer.

> **Tú:** Dina, pon una alarma.<br>
> **Dina:** ¿A qué hora pongo la alarma?<br>
> **Tú:** A las siete y media de la mañana.<br>
> **Dina:** Alarma puesta para mañana a las 7:30.<br>
> **Tú:** No, mejor a las ocho.<br>
> **Dina:** Alarma cambiada: suena mañana a las 8:00.<br>
> **Tú:** Pon música.<br>
> **Dina:** No puedo poner música. Sí puedo ponerte alarmas y temporizadores.

Lo que no sabe hacer (música, llamadas, mensajes, búsquedas) lo rechaza en lugar de simularlo.

## Interfaz y experiencia (app 2.5)

La versión **2.5** renueva la interfaz por completo manteniendo los personajes dibujados a mano:

- **Paletas clara y oscura (`LightMeadow` y `NightMeadow`)**: superficies limpias de alto contraste,
  **Plus Jakarta Sans** con cifras tabulares (`tnum`) para cuentas atrás sin saltos visuales e
  iconos vectoriales redondeados.
- **Dos personajes animados en `Canvas`**: **Brote** y **Musgo**, con volumen, sombreado, muelles en
  hojas y brazos, labios sincronizados por vocales, aura radial animada y rutina en reposo.
- **Tres vistas en la barra inferior**: **Voz** (escucha continua y tarjetas contextuales en vivo),
  **Chat** (modo texto con botón «Nueva» y widgets interactivos) y **Mis cosas** (control directo de
  temporizadores, alarmas, cronómetros y lista de la compra).
- **Ajustes agrupados y Diagnóstico**: selector de sensibilidad del wake word, elección de voz
  (**Natural** en 8 pasos, **Rápida** en 4 pasos o Piper), STT de Android o Moonshine y una pantalla
  de **Diagnóstico** que mide en el propio móvil el tiempo exacto de cada etapa hasta la primera voz.

<p align="center">
  <img src="docs/img/voz-oscuro.png" width="250" alt="Modo oscuro NightMeadow: Brote con aura radial y lista de la compra interactiva">
  <img src="docs/img/musgo.png" width="250" alt="Personaje Musgo escuchando en modo voz">
  <img src="docs/img/diagnostico.png" width="250" alt="Pantalla de Diagnóstico con resumen y tiempos por etapa hasta el primer sonido">
</p>

## Arquitectura

<p align="center"><img src="docs/img/como-funciona.svg" width="820" alt="Esquema de un turno: wake word «Dina», STT, Dina 4.6 escribe alarm.add(7:00 mañana, day=mañana), el motor de diálogo y ToolEngine ejecutan, la respuesta sale del resultado y Supertonic la dice"></p>

El diseño separa por completo interpretación y ejecución:

- **LLM.** **Dina 4.6** (LFM2.5 de Liquid AI con LoRA `r=32`, GGUF en llama.cpp) traduce la frase a
  operaciones de un contrato compacto, una por línea ([docs/contrato.md](docs/contrato.md)). La
  decodificación está restringida por una gramática GBNF generada a partir de la tabla de
  operaciones. El prompt incluye el estado visible (hora, alarmas, temporizadores, lista, turno
  anterior; unos 120 tokens), lo que permite resolver «la de las siete» o «quítale cinco minutos».
- **Motor.** Código Kotlin determinista que resuelve referencias, gestiona pendientes, deshacer y
  políticas, aplica validaciones ligeras de intención (*grounding* para chistes/curiosidades y
  productos), ejecuta sobre `ToolEngine` y genera la respuesta con plantillas a partir del
  resultado ([docs/motor.md](docs/motor.md)). El modelo nunca toca el estado ni redacta confirmaciones.
- **Texto libre acotado.** En charla, la respuesta la escribe el modelo; tras una acción puede añadir
  una coletilla. Un filtro rechaza horas, afirmaciones de haber hecho algo, referencias a datos del
  usuario ajenos al turno y afirmaciones de ser una persona (máx. 50 palabras en charla, 25 y sin
  números en coletillas). Chistes y curiosidades salen de bancos locales (~300 de cada tipo).
- **Latencia.** El prefill del estado se hace mientras el usuario habla y se reutiliza mediante
  instantáneas de la caché KV (`PromptCache`); al final solo se procesa la transcripción. El modelo
  tarda **0,28 s** en 1.2B y **0,14 s** en 350M en PC (**0,37 s** y **0,08 s** con prefill en el S26 Ultra).
- **TTS.** Supertonic 3 en ONNX Runtime 1.24.3 con pesos de 8 bits, *classifier-free guidance* (CFG)
  separada del estimador, recorte del silencio que el modelo añade alrededor de cada frase,
  reproducción en streaming por frases y caché LRU de audio.
- **Wake word y STT.** openWakeWord con una cabeza propia para «Dina» evaluada cada 80 ms y puerta
  de silencio; STT en el dispositivo con el reconocedor de Android o Moonshine.

Detalle completo en [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Evaluación

Todas las cifras salen de `.\dev.ps1 eval`, que ejecuta en el PC el mismo motor, la misma build de
llama.cpp y el mismo GGUF que la app.

- **Episodio.** Hora, estado inicial y uno o varios turnos. Se puntúa el estado final y la
  respuesta, no el texto del modelo; un episodio parcial cuenta como fallo.
- **RW2 (RealWorld v2).** Conjunto de desarrollo: 432 episodios en 11 categorías (órdenes,
  consultas, referencias, ambigüedad, respuestas a preguntas, correcciones, multiacción,
  interrupciones, errores, fuera de alcance, charla); 20 % en español de Latinoamérica y 123 con
  ruido de STT. v2.1 añade 64 de conversiones (496 episodios). En [benchmark/realworld_v2/](benchmark/realworld_v2/).
- **Dina-Real.** Prueba ciega para medir sobreajuste a RW2: 100 situaciones y 144 frases dictadas
  sin corregir. No se usa para ajustar nada y cada modelo se mide una sola vez.
- **Techo del diseño.** Con un modelo oráculo que devuelve la salida esperada, el motor obtiene el
  **100 %** en RW2 v2.1: los fallos restantes son del modelo.
- **Afirmaciones falsas.** Turnos en los que Dina dice haber hecho algo que no hizo.

Intervalos de Wilson al 95 % entre corchetes; comparaciones entre modelos con McNemar pareado.

## Resultados

<p align="center"><img src="docs/img/evolucion.svg" width="820" alt="Gráfica: RW2 y Dina-Real por modelo, de 35,6 % (Dina 2) a 92,1 % y 92,0 % (Dina 4.6 1.2B, Dina 2.5) y 88,2 % y 88,0 % (Dina 4.6 350M, Dina Lite 2.5)"></p>

Con el lote `refuerzo46` (+6.471 ejemplos generados por cuatro familias —`luna`, `terra`, `sol` y
`gemma`—, hasta **14.207 ejemplos** en total), **Dina 4.6 1.2B** sube de 86,1 % a **92,1 %** en
RW2 v2.0 y de 85,0 % a **92,0 %** en la prueba ciega Dina-Real (en F16 alcanza **93,8 %**). En el
**350M de Dina Lite**, el ajuste completo degradaba la copia literal de nombres y cantidades, por lo
que se entrenó con LoRA `r=32`, subiendo de 79,9 % a **88,2 %** en RW2 y de 79,0 % a **88,0 %** en
Dina-Real. En ambos modelos las afirmaciones falsas siguen en **0,0 %**.

| Medida | Dina 4.5 1.2B | **Dina 4.6 1.2B** | Dina 4.6 350M |
|---|---:|---:|---:|
| RW2 v2.0 (432) | 86,1 % [82,5–89,1] | **92,1 % [89,2–94,3]** | 88,2 % [84,8–90,9] |
| RW2 v2.1 (496) | 87,3 % [84,1–89,9] | **92,9 % [90,3–94,9]** | 88,9 % [85,8–91,4] |
| Conversiones (64) | 95,3 % [87,1–98,4] | **98,4 % [91,7–99,7]** | 93,8 % [85,0–97,5] |
| Dina-Real (100) | 85,0 % [76,7–90,7] | **92,0 % [85,0–95,9]** | 88,0 % [80,2–93,0] |
| Pregunta cuando falta un dato | 94,9 % | **97,9 %** | 95,8 % |
| Cambia algo que no debía | 3,0 % | **1,0 %** | 2,0 % |
| Afirmaciones falsas | 0 / 678 turnos | **0 / 683** | 0 / 681 |

<p align="center"><img src="docs/img/categorias.svg" width="820" alt="Gráfica: RW2 v2.1 por categoría, Dina 4.5 frente a Dina 4.6 1.2B y 350M; total 87,3 → 92,9 %, interrupciones 69,4 → 86,1 %, fuera de alcance 89,7 → 100,0 %"></p>

El salto global en RW2 v2.1 es significativo tanto en 1.2B (`87,3 → 92,9 %`, McNemar pareado
`p = 0,0005`) como en 350M (`81,5 → 88,9 %`, `p < 0,0001`), y ninguna categoría empeora de forma
significativa. **Consultas** y **Fuera de alcance** llegan al **100 %**, y las mayores subidas están
en **Interrupciones** (`69,4 → 86,1 %`), **Errores** (`84,6 → 94,9 %`) y **Ambigüedad** (`82,5 → 92,5 %`).

<p align="center"><img src="docs/img/latencia.svg" width="820" alt="Gráfica en PC: del fin de la frase al primer sonido, ≈2,96 s sin optimizar, ≈1,68 s en Dina 2.3, 0,88 s en Dina 2.4 (0,58 s con la voz rápida) y 0,49 s en Dina Lite"></p>

Del fin de la transcripción al primer audio en el mismo PC (`.\dev.ps1 latency`), las
optimizaciones bajan el tiempo de **≈2,96 s** (sin optimizar) y **≈1,68 s** (Dina 2.3) a **0,88 s**
con 8 pasos en el TTS, **0,58 s** con la voz «Rápida» (4 pasos), **0,49 s** en Dina Lite y
**0,18 s** en caché. La ganancia sale del prefill anticipado, el TTS en streaming, las
convoluciones 1×1 como `MatMul`, la CFG separada y el recorte del silencio inicial (~0,5 s).

En **dispositivo real (Galaxy S26 Ultra, `Dina 2.5` release en frío)** con `.\dev.ps1 phone-latency`
(`AudioTrack.getTimestamp` activo, +~70–84 ms de arranque en el HAL):

| Edición (Galaxy S26 Ultra) | Prefill + LLM | Síntesis TTS | **Primer sonido (en frío)** | Con caché TTS |
|---|---:|---:|---:|---:|
| **Dina 2.5** (Natural · 8 pasos) | 0,37 s | 0,78 s | **1,16 s** *(1,49 s en caliente)* | ~0,37 s |
| **Dina 2.5** (Rápida · 4 pasos) | 0,37 s | 0,47 s | **0,84 s** *(0,96 s en 2.ª pasada)* | ~0,37 s |
| **Dina Lite 2.5** (350M · 4 pasos) | 0,08 s | 0,32 s | **0,40 s** | **0,08 s** |

Detalle completo (PC y Galaxy S26 Ultra) en [docs/HISTORY.md](docs/HISTORY.md#latencia-en-dispositivo-real-galaxy-s26-ultra).

<details>
<summary>Todos los modelos</summary>

| Modelo | Cuantización | Entrenamiento | RW2 v2.0 | Dina-Real | Latencia del modelo (p50) |
|---|---|---|---:|---:|---:|
| Dina 2 350M | Q6_K | 5.816 conversaciones | 35,6 % | – | 0,31 s |
| Dina 2.5 350M | Q6_K | 5.000 conversaciones | 38,7 % | – | 0,30 s |
| Dina 3 1.2B (app 2.0) | Q4_K_M | 6.000 conversaciones | 45,4 % | 42,0 % | 0,69 s |
| Dina 3 1.2B (app 2.1) | Q4_K_M | 6.000 conversaciones | 56,3 % | 54,0 % | 0,68 s |
| Dina 4 Preview 350M | Q8_0 | 1.275 ejemplos | 51,9 % | 53,0 % | – |
| Dina 4 Preview 1.2B | Q4_K_M | 1.275 ejemplos | 62,0 % | 62,0 % | – |
| Dina 4 350M | Q8_0 | 2.967 ejemplos | 65,7 % | 64,0 % | 0,42 s |
| Dina 4 1.2B, sin prefill anticipado | Q4_K_M | 2.967 ejemplos | 70,8 % | 74,0 % | 0,69 s |
| Dina 4 1.2B (app 2.2–2.2.2) | Q4_K_M | 2.967 ejemplos | 70,1 % | 74,0 % | 0,28 s |
| Dina 4.5 350M (Dina Lite 2.4–2.4.5) | Q8_0 | 7.736 ejemplos | 79,9 % | 79,0 % | 0,14 s |
| Dina 4.5 1.2B (app 2.3–2.4.5) | Q4_K_M | 7.736 ejemplos | 86,1 % | 85,0 % | 0,29 s |
| Dina 4.6 350M LoRA (Dina Lite 2.5) | Q8_0 | 14.207 ejemplos | 88,2 % | 88,0 % | 0,14 s |
| **Dina 4.6 1.2B (Dina 2.5)** | Q4_K_M | 14.207 ejemplos | **92,1 %** | **92,0 %** | **0,28 s** |

Latencia: mediana por turno en PC (6 hilos), de la transcripción a las acciones. Dina 2, 2.5 y 3
generan llamadas JSON y redactan la respuesta; Dina 4, 4.5 y 4.6 generan operaciones del contrato.
Historia y lecciones en [docs/HISTORY.md](docs/HISTORY.md).

</details>

## Instalación

Dos ediciones del mismo código; solo cambian el modelo (`BrainRegistry`) y los valores por defecto
(`AppVariant`).

<p align="center"><img src="docs/img/memoria.svg" width="820" alt="Gráfica: pesos de los modelos cargados, 836 MB en Dina (LLM 730,9, TTS 102,3, wake word 3,2) y 485 MB en Dina Lite (LLM 379,2)"></p>

| Edición | APK | LLM | Pesos cargados | RW2 / Dina-Real | TTS |
|---|---|---|---:|---:|---|
| **Dina** | `Dina-2.5.apk` (~1 GB) | Dina 4.6 1.2B Q4_K_M (731 MB) | 836 MB | 92,1 % / 92 % | Natural (8 pasos) o Rápida (4) |
| **Dina Lite** | `Dina-Lite-2.5.apk` (~0,7 GB) | Dina 4.6 350M Q8_0 (379 MB) | 485 MB | 88,2 % / 88 % | 4 pasos |

Requisitos: Android 14 o superior, arm64 (con soporte de páginas de 16 KB), ~2,2 GB libres (1,4 GB
para Lite) entre APK y copia de los modelos.

1. Descarga la APK de la [última versión](https://github.com/Kakauet/Dina/releases/latest).
2. Instálala permitiendo apps de esa fuente.
3. En el primer arranque copia los modelos a la memoria interna. Requiere permisos de micrófono,
   notificaciones y alarmas exactas; Ajustes indica los que falten.

**Si vienes de la 2.3 o anterior, desinstala primero**: desde la 2.4 se usa la clave de firma
actual y Android no permite actualizar sobre la 2.3 (las versiones 2.4+ sí actualizan encima). Se
pierden alarmas, temporizadores y lista (no hay copia en la nube).

Ambas ediciones pueden convivir (`applicationId` distinto, estado independiente), pero las dos
escuchan el micrófono: conviene activar solo una.

## Compilación

Requisitos:

- Windows con PowerShell 5.1 o superior; todos los comandos pasan por `dev.ps1`.
- JDK 17, Android SDK 36, NDK 27.1.12297006 y CMake 3.22.1. `dev.ps1` busca el JDK en las rutas
  habituales y el SDK en `%LOCALAPPDATA%\Android\Sdk`; si no, define `JAVA_HOME` y `ANDROID_HOME`.
- Herramientas de PC (`eval`, `latency`, `llm-bench`): [w64devkit](https://github.com/skeeto/w64devkit)
  en `C:\w64devkit` (o `W64DEVKIT`). Entrenamiento (`train`): WSL con Ubuntu 22.04, entorno conda
  `ml` (PyTorch, Transformers, PEFT) y GPU NVIDIA de 8 GB.

```powershell
git clone https://github.com/Kakauet/Dina.git
cd Dina
git submodule update --init      # llama.cpp
.\dev.ps1 test                   # tests JVM, sin modelos ni móvil -> "OK <n> tests"
```

APK de release con modelos (colocados en `models/` según [models/README.md](models/README.md)):

```powershell
.\dev.ps1 keystore               # una vez: clave de firma en %USERPROFILE%\.dina\
.\dev.ps1 apk                    # -> dist\Dina-2.5.apk y dist\Dina-Lite-2.5.apk
.\dev.ps1 install release        # instala la APK firmada por USB; `install lite release` para Dina Lite
```

Las actualizaciones deben firmarse con la misma clave: guarda una copia de `%USERPROFILE%\.dina\`.
`DINA_SIGNING` apunta a otro `release.properties`.

Desarrollo con el móvil por USB (APK de depuración sin modelos):

```powershell
.\dev.ps1 push-models            # una vez; `push-models lite` para Dina Lite
.\dev.ps1 install                # compila e instala; `install lite`
.\dev.ps1 screenshots            # capturas de todas las pantallas y personajes (Robolectric)
```

`.\dev.ps1` sin argumentos lista todos los comandos. Las gráficas se regeneran con
`python scripts/charts/make_charts.py`.

## Modelos

No están en el repositorio; [models/README.md](models/README.md) indica el origen de cada uno. Los
modelos **Dina 4.6** (1.2B y 350M) y la cabeza del wake word se publican en la *release*; Supertonic 3,
Piper, Moonshine y openWakeWord se descargan de sus autores. **Varios tienen licencias no comerciales
o con condiciones**: ver [THIRD_PARTY.md](THIRD_PARTY.md).

## Estructura

| Carpeta | Contenido |
|---|---|
| `android/` | App (Kotlin, Jetpack Compose, llama.cpp por JNI). En `app/src/main/java/com/kakauet/dina/`: `tools/` (motor de herramientas), `dialog/` (motor de diálogo y *grounding*), `brain/` (`Dina45Brain`, prompt y gramática GBNF), `voice/` (wake word, STT y Supertonic), `ui/` (`theme/`, `character/` Brote y Musgo, `components/`, `widgets/`, `screens/`). Tests, generador de datos y evaluador en `app/src/test/`. |
| `benchmark/` | RW2 (`realworld_v2/`), RealWorld200 (histórico) y Dina-Real (ciego). |
| `scripts/` | Herramientas de PC, una carpeta por tema: `charts/` (gráficas del README), `data/` (pipeline de datos de entrenamiento), `eval/` (comparación de informes), `models/` (preparación de modelos para la APK, Piper y Moonshine), `train/` (LoRA y exportación a GGUF), `tts/` (conversión de Supertonic y bancos de prueba) y `wakeword/` (entrenamiento y evaluación del wake word). |
| `docs/` | Arquitectura, contrato, motor, datos, entrenamiento, historia y hoja de ruta. |
| `models/`, `data/` | Pesos y datos locales (fuera de Git). |

[AGENTS.md](AGENTS.md) es la guía para agentes de código (Claude Code, Codex).

## Estado

Versión **2.5** con **Dina 4.6** (noviembre de 2026). Consultas y peticiones fuera de alcance llegan
al 100 % en RW2; queda seguir afinando multiacción (80 %) y retomar pendientes (85 %), además de
verificar el tacto y la fluidez de la nueva UI en el móvil; ver [docs/ROADMAP.md](docs/ROADMAP.md).

## Licencia

Código propio bajo [MIT](LICENSE), © 2026 Kakauet. Los modelos y bibliotecas de terceros mantienen
sus licencias ([THIRD_PARTY.md](THIRD_PARTY.md)).
