package com.kakauet.dina.voice

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import java.io.File
import androidx.core.app.NotificationCompat
import com.kakauet.dina.brain.EngineExecutor
import com.kakauet.dina.DinaApplication
import com.kakauet.dina.config.AppVariant
import com.kakauet.dina.core.ConversationController
import com.kakauet.dina.core.LoadStage
import com.kakauet.dina.core.TurnOrigin
import com.kakauet.dina.core.VoiceState
import com.kakauet.dina.dina
import com.kakauet.dina.llm.NativeLlmEngine
import com.kakauet.dina.models.ModelInstaller
import com.kakauet.dina.tools.DinaTools
import com.kakauet.dina.ui.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service that owns Dina's models while the app is visible (or always, with
 * background listening). It only handles Android lifecycle: loading, notification, wake lock
 * and commands. Turns run in [com.kakauet.dina.core.ConversationController]; audio in [VoicePipeline].
 */
class DinaService : Service() {
    private val graph by lazy { dina }
    private val settings get() = graph.settings
    private val store get() = graph.store
    private val controller get() = graph.controller

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val loads = SerialLoads(scope)

    // The fields below are written only on the main thread: lifecycle, commands and the load's own
    // steps run there (the heavy work inside a load runs on IO). @Volatile marks those that the voice
    // pipeline or a background job also reads.
    @Volatile private var textJob: Job? = null
    private var llm: NativeLlmEngine? = null
    private var stt: MoonshineStt? = null
    private var voice: SpeechVoice? = null
    private var polished: PolishedVoice? = null
    private var prewarm: Job? = null
    private var wake: WakeWordDetector? = null
    @Volatile private var pipeline: VoicePipeline? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var loadedMoonshine = false
    /** What the load in progress was started with, until it ends. */
    private var initializingMoonshine: Boolean? = null
    /** What the loaded voice was built with: a different choice, thread count or provider reloads it. */
    private var loadedVoice: Triple<VoiceChoice, Int, OrtProvider>? = null
    private var initializingVoice: Triple<VoiceChoice, Int, OrtProvider>? = null
    @Volatile private var voiceEnabled = true
    @Volatile private var appVisible = true
    private var benchmarkPending = false
    private var pendingLatencySpec: String? = null
    @Volatile private var latencyJob: Job? = null
    private val pendingText = ArrayDeque<String>()

    private val ready get() = store.session.value.ready
    private val turnInProgress get() = controller.isBusy || pipeline?.isTurnActive == true || textJob?.isActive == true || latencyJob?.isActive == true

    override fun onCreate() {
        super.onCreate()
        running = true
        startForeground(NOTIFICATION_ID, notification("Preparando Dina…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        updateWakeLock()
        scope.launch { store.session.map { it.state }.distinctUntilChanged().collect { updateNotification() } }
        reload()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                pipeline?.stopListening()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_BENCHMARK -> {
                benchmarkPending = true
                if (ready && !turnInProgress) runBenchmark()
            }
            ACTION_LATENCY_SUITE -> {
                pendingLatencySpec = intent.getStringExtra(EXTRA_LATENCY_SPEC) ?: "suite=all"
                if (ready && !turnInProgress) runLatencySuite()
            }
            ACTION_TEXT -> intent.getStringExtra(EXTRA_TEXT)?.trim()?.takeIf { it.isNotEmpty() }?.let { text ->
                if (ready && !turnInProgress) runTextTurn(text) else synchronized(pendingText) { pendingText.addLast(text) }
            }
            ACTION_NEW_CONVERSATION -> {
                pipeline?.stopListening()
                controller.newConversation()
                if (ready) {
                    store.setState(VoiceState.IDLE, idleDetail())
                    if (mayListen()) pipeline?.startListening()
                }
            }
            ACTION_PAUSE_VOICE -> {
                voiceEnabled = false
                pipeline?.stopListening()
                if (ready) store.setState(VoiceState.IDLE, ConversationController.TEXT_IDLE)
                updateNotification()
            }
            ACTION_RESUME_VOICE -> {
                voiceEnabled = true
                if (ready) {
                    store.setState(VoiceState.IDLE)
                    if (mayListen()) pipeline?.startListening()
                }
                updateNotification()
            }
            ACTION_RETRY -> if (!loads.isActive) reload()
            ACTION_APP_FOREGROUND -> {
                appVisible = true
                if (ready && mayListen()) pipeline?.startListening() else if (!voiceEnabled) pipeline?.stopListening()
                updateWakeLock()
            }
            ACTION_APP_BACKGROUND -> {
                appVisible = false
                if (!settings.backgroundListening) {
                    pipeline?.stopListening()
                    if (!turnInProgress) stopSelf()
                } else {
                    if (ready && mayListen()) pipeline?.startListening()
                    updateWakeLock()
                }
            }
            ACTION_SETTINGS_CHANGED -> onSettingsChanged()
            ACTION_WAKE_DIAGNOSTIC_LABEL -> intent.getStringExtra(EXTRA_WAKE_LABEL)?.let { pipeline?.wakeDiagnostics?.label(it) }
        }
        return if (settings.backgroundListening) START_STICKY else START_NOT_STICKY
    }

    private fun onSettingsChanged() {
        val desiredMoonshine = settings.moonshineStt
        val desiredVoice = voiceSettings()
        // Applied in place: Supertonic's steps and llama.cpp's threads.
        (voice as? SupertonicVoice)?.steps = settings.supertonicSteps
        llm?.setThreads(settings.llmThreads)
        val modelsChanged = loadedMoonshine != desiredMoonshine ||
            (initializingMoonshine != null && initializingMoonshine != desiredMoonshine) ||
            (ready && loadedVoice != desiredVoice) ||
            (initializingVoice != null && initializingVoice != desiredVoice)
        if (modelsChanged) {
            reload()
        } else if (!settings.dinaActive) {
            pipeline?.stopListening()
        } else if (mayListen() && (settings.moonshineStt || store.session.value.state == VoiceState.IDLE)) {
            pipeline?.startListening()
        }
        if (!appVisible && !settings.backgroundListening && !turnInProgress) stopSelf()
        updateWakeLock()
        updateNotification()
    }

    private fun mayListen() = voiceEnabled && settings.dinaActive && (appVisible || settings.backgroundListening)

    private fun idleDetail() = if (voiceEnabled) VoiceState.IDLE.label else ConversationController.TEXT_IDLE

    private fun voiceSettings() = Triple(settings.voice, settings.voiceThreads, settings.voiceProvider)

    /** Stops listening and loads the models again, after any load in progress has ended (see [SerialLoads]). */
    private fun reload() {
        pipeline?.stopListening()
        val useMoonshine = settings.moonshineStt
        val targetVoice = voiceSettings()
        initializingMoonshine = useMoonshine
        initializingVoice = targetVoice
        loads.launch(Dispatchers.Main) { initialize(useMoonshine, targetVoice) }
    }

    /**
     * Runs on the main thread, so the service's fields are only written there; files and models
     * load on IO. What it creates is owned by [LoadedResources] until it is published in one step
     * (no suspension in between), so a cancelled or failed load closes it all.
     */
    private suspend fun initialize(useMoonshine: Boolean, targetVoice: Triple<VoiceChoice, Int, OrtProvider>) {
        var stage = "preparar el almacenamiento"
        val spec = graph.brainSpec
        val created = LoadedResources()
        try {
            store.updateSession { it.copy(debugError = "") }
            store.setLoading(LoadStage.STORAGE, "Comprobando el almacenamiento…")
            closeOffMain(detachModels())
            stage = "copiar los modelos locales"
            val (choice, voiceThreads, provider) = targetVoice
            val files = withContext(Dispatchers.IO) {
                ModelInstaller(this@DinaService).install(spec.model, spec.displayName, includeMoonshine = useMoonshine, voice = choice) { detail, done ->
                    store.setLoading(LoadStage.COPY, detail, done)
                }
            }
            val loadStart = System.nanoTime()
            stage = "cargar ${spec.displayName}"
            store.setLoading(LoadStage.BRAIN, "Cargando ${spec.displayName}…")
            val llmThreads = settings.llmThreads
            // Registered as soon as it exists: a cancelled load closes it when the native call returns.
            val engine = created.own(NativeLlmEngine())
            engine.load(files.llm.absolutePath, llmThreads, spec.model.contextSize)
            val loadedStt = if (!useMoonshine) null else {
                stage = "cargar Moonshine Spanish Base"
                store.setLoading(LoadStage.EAR, "Cargando Moonshine Spanish Base…")
                withContext(Dispatchers.IO) { created.own(MoonshineStt(files)) }
            }
            stage = "cargar la voz ${choice.label}"
            store.setLoading(LoadStage.VOICE, "Cargando la voz ${choice.label}…")
            val speechVoice = withContext(Dispatchers.IO) {
                created.own(
                    when (choice) {
                        VoiceChoice.SUPERTONIC_F2 -> SupertonicVoice(files.supertonic, "F2", voiceThreads, provider, settings.supertonicSteps)
                        VoiceChoice.PIPER_SHARVARD -> PiperVoice(this@DinaService, files)
                    },
                )
            }
            stage = "cargar el detector de «Dina»"
            store.setLoading(LoadStage.WAKE, "Cargando el detector de «Dina»…")
            val loadedWake = withContext(Dispatchers.IO) { created.own(WakeWordDetector(files)) }

            // Published in one step, with no suspension point: from here on the service owns everything.
            stage = "preparar la escucha"
            // The pipeline hears the finished voice: silence cut, sentences cached on disk (cacheDir/speech).
            val finishedVoice = PolishedVoice(speechVoice, SilenceTrim.Config(), LruSpeechCache(directory = File(cacheDir, "speech")))
            created.handOff()
            llm = engine; stt = loadedStt; voice = speechVoice; polished = finishedVoice; wake = loadedWake
            controller.attach(spec.create(engine, EngineExecutor(graph.tools)))
            pipeline = VoicePipeline(this, settings, store, controller, loadedStt, finishedVoice, loadedWake, scope, ::mayListen)
            loadedMoonshine = useMoonshine
            initializingMoonshine = null
            initializingVoice = null
            loadedVoice = targetVoice
            store.updateSession { it.copy(state = VoiceState.IDLE, detail = idleDetail(), ready = true, loadProgress = 1f) }
            val modelLoadMs = (System.nanoTime() - loadStart) / 1_000_000.0
            // Off the main thread: Debug.getMemoryInfo reads /proc/<pid>/smaps.
            scope.launch {
                store.updateMetrics {
                    it.copy(
                        modelLoadMs = modelLoadMs,
                        sttInitMs = loadedStt?.initMs, ttsInitMs = speechVoice.initMs, ttsWarmupMs = speechVoice.warmupMs,
                        ramMb = DeviceStats.memoryMb(), cpuTemperatureC = DeviceStats.temperatureC(), modelBytes = files.llm.length(),
                        backend = "llama.cpp CPU · LFM2.5 · ARM64 KleidiAI · $llmThreads hilos",
                        variant = "${AppVariant.label} · ${spec.displayName} (${spec.model.quantization}) · ${AppVariant.fastCores} de ${AppVariant.cores} núcleos rápidos",
                        voice = "${finishedVoice.description} · $voiceThreads hilos",
                    )
                }
            }
            if (mayListen()) pipeline?.startListening()
            if (benchmarkPending) runBenchmark()
            if (pendingLatencySpec != null) runLatencySuite()
            drainPendingText()
            // The common short answers, a few seconds later and only while nobody is talking to Dina.
            prewarm = scope.launch {
                delay(PREWARM_DELAY_MS)
                finishedVoice.prewarm(CommonPhrases.ALL) { !isActive || store.session.value.state != VoiceState.IDLE || turnInProgress }
            }
        } catch (cancelled: CancellationException) {
            closeOffMain(created)
            throw cancelled
        } catch (error: Throwable) {
            closeOffMain(created)
            closeOffMain(detachModels())
            initializingMoonshine = null
            initializingVoice = null
            val reason = error.message?.lineSequence()?.firstOrNull()?.take(140).orEmpty()
            Log.e(TAG, "Fallo al $stage", error)
            store.updateSession {
                it.copy(
                    state = VoiceState.ERROR,
                    detail = if (reason.isBlank()) "No he podido $stage." else "No he podido $stage: $reason",
                    ready = false,
                    debugError = error.stackTraceToString(),
                )
            }
        }
    }

    /** Runs [first] and then any text queued meanwhile, in order. */
    private fun runTextTurn(first: String) {
        textJob = scope.launch {
            var next: String? = first
            while (next != null) {
                controller.runTurn(next, TurnOrigin.TEXT)
                next = synchronized(pendingText) { pendingText.removeFirstOrNull() }
            }
            withContext(Dispatchers.Main) {
                if (ready && !controller.isBusy && pipeline?.isTurnActive != true) {
                    store.setState(VoiceState.IDLE, idleDetail())
                    if (mayListen()) pipeline?.startListening()
                }
            }
        }
    }

    private fun drainPendingText() {
        if (turnInProgress) return
        synchronized(pendingText) { pendingText.removeFirstOrNull() }?.let(::runTextTurn)
    }

    private fun runBenchmark() {
        benchmarkPending = false
        pipeline?.runBenchmark()
    }

    private fun runLatencySuite() {
        val spec = pendingLatencySpec ?: return
        val engine = llm ?: return
        val rawVoice = voice ?: return
        pendingLatencySpec = null
        prewarm?.cancel(); prewarm = null
        pipeline?.stopListening()
        latencyJob = scope.launch {
            withContext(Dispatchers.Main) { updateWakeLock() }
            val outDir = File(getExternalFilesDir(null), "latency").apply { mkdirs() }
            val doneFile = File(outDir, "DONE").apply { delete() }
            try {
                val device = listOf(Build.MANUFACTURER, Build.MODEL).filter { it.isNotBlank() }.distinct().joinToString(" ")
                val result = DeviceLatencyBench.runSuite(
                    spec = spec,
                    llm = engine,
                    rawVoice = rawVoice,
                    brainSpec = graph.brainSpec,
                    device = device,
                    llmThreads = settings.llmThreads,
                    voiceThreads = settings.voiceThreads,
                    outDir = outDir,
                    readStats = { DeviceLatencyBench.StatsSnapshot(DeviceStats.memoryMb(), DeviceStats.temperatureC()) },
                    audioProbe = { audio -> DeviceLatencyBench.measureAudioProbe(audio) },
                    onProgress = { status ->
                        Log.i(LATENCY_TAG, "DINA_LATENCY_PROGRESS $status")
                        store.setState(VoiceState.THINKING, "Latencia: $status")
                    },
                )
                result.summaryMarkdown.lineSequence().forEach { line -> Log.i(LATENCY_TAG, line) }
                Log.i(LATENCY_TAG, "DINA_LATENCY_JSON ${result.summaryJson.replace('\n', ' ')}")
                doneFile.writeText("OK ${outDir.absolutePath}\n", Charsets.UTF_8)
                Log.i(LATENCY_TAG, "DINA_LATENCY_DONE ${outDir.absolutePath}")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.e(LATENCY_TAG, "DINA_LATENCY_ERROR ${error.message}", error)
                doneFile.writeText("ERROR ${error.message ?: error.javaClass.simpleName}\n", Charsets.UTF_8)
            } finally {
                withContext(Dispatchers.Main) {
                    latencyJob = null
                    updateWakeLock()
                    if (!appVisible && !settings.backgroundListening) {
                        stopSelf()
                    } else {
                        if (ready && !controller.isBusy && pipeline?.isTurnActive != true) {
                            store.setState(VoiceState.IDLE, idleDetail())
                            if (mayListen()) pipeline?.startListening()
                        }
                        drainPendingText()
                    }
                }
            }
        }
    }

    /**
     * Takes the loaded models away from the service (main thread) and returns them for the caller to close.
     * They close newest first: pipeline, detector, voice, Moonshine and llama.cpp. Closing the finished
     * voice waits for a sentence being synthesized (the background prewarm) to end.
     */
    private fun detachModels(): LoadedResources {
        controller.attach(null)
        prewarm?.cancel(); prewarm = null
        val detached = LoadedResources()
        listOfNotNull(llm, stt, polished ?: voice, wake, pipeline).forEach { detached.own(it) }
        pipeline = null; wake = null; polished = null; voice = null; stt = null; llm = null
        loadedVoice = null
        return detached
    }

    /** Closes on IO even when the load was cancelled. */
    private suspend fun closeOffMain(resources: LoadedResources) = withContext(NonCancellable + Dispatchers.IO) { resources.close() }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 1, Intent(this, DinaService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, DinaApplication.VOICE_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Dina está activa")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, "Detener", stop)
            .build()
    }

    private fun updateNotification() {
        val state = store.session.value.state
        val text = when (state) {
            VoiceState.ERROR -> "Abre Dina para revisar el problema."
            VoiceState.IDLE -> if (voiceEnabled) VoiceState.IDLE.label else "Modo texto: el micrófono está en pausa"
            else -> state.label
        }
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(text))
    }

    private fun updateWakeLock() {
        val shouldHold = latencyJob?.isActive == true || (settings.backgroundListening && settings.listenScreenOff && !appVisible)
        if (shouldHold && wakeLock?.isHeld != true) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Dina::WakeWord")
                .apply { setReferenceCounted(false); acquire() }
        } else if (!shouldHold && wakeLock?.isHeld == true) wakeLock?.release()
    }

    override fun onDestroy() {
        // A load in progress closes what it created itself (LoadedResources); only published models are closed here.
        latencyJob?.cancel(); textJob?.cancel(); loads.cancel()
        detachModels().close()
        DinaTools.flush()
        if (wakeLock?.isHeld == true) wakeLock?.release()
        scope.cancel()
        running = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** Commands for the service; the UI never holds a reference to it. */
    companion object {
        private const val PREWARM_DELAY_MS = 6_000L
        private const val ACTION_START = "com.kakauet.dina.START"
        private const val ACTION_STOP = "com.kakauet.dina.STOP"
        private const val ACTION_BENCHMARK = "com.kakauet.dina.BENCHMARK"
        private const val ACTION_LATENCY_SUITE = "com.kakauet.dina.LATENCY_SUITE"
        private const val ACTION_TEXT = "com.kakauet.dina.TEXT"
        private const val ACTION_NEW_CONVERSATION = "com.kakauet.dina.NEW_CONVERSATION"
        private const val ACTION_PAUSE_VOICE = "com.kakauet.dina.PAUSE_VOICE"
        private const val ACTION_RESUME_VOICE = "com.kakauet.dina.RESUME_VOICE"
        private const val ACTION_RETRY = "com.kakauet.dina.RETRY"
        private const val ACTION_APP_FOREGROUND = "com.kakauet.dina.APP_FOREGROUND"
        private const val ACTION_APP_BACKGROUND = "com.kakauet.dina.APP_BACKGROUND"
        private const val ACTION_SETTINGS_CHANGED = "com.kakauet.dina.SETTINGS_CHANGED"
        private const val ACTION_WAKE_DIAGNOSTIC_LABEL = "com.kakauet.dina.WAKE_DIAGNOSTIC_LABEL"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_WAKE_LABEL = "wake_label"
        const val EXTRA_LATENCY_SPEC = "latency_spec"
        private const val NOTIFICATION_ID = 100
        private const val TAG = "DinaService"
        private const val LATENCY_TAG = "DinaLatency"

        private fun send(context: Context, action: String, configure: Intent.() -> Unit = {}) {
            context.startForegroundService(Intent(context, DinaService::class.java).setAction(action).apply(configure))
        }

        fun start(context: Context) = send(context, ACTION_START)
        fun sendText(context: Context, text: String) = send(context, ACTION_TEXT) { putExtra(EXTRA_TEXT, text) }
        fun newConversation(context: Context) = send(context, ACTION_NEW_CONVERSATION)
        fun pauseVoice(context: Context) = send(context, ACTION_PAUSE_VOICE)
        fun resumeVoice(context: Context) = send(context, ACTION_RESUME_VOICE)
        fun retry(context: Context) = send(context, ACTION_RETRY)
        fun settingsChanged(context: Context) = send(context, ACTION_SETTINGS_CHANGED)
        fun benchmark(context: Context) = send(context, ACTION_BENCHMARK)
        fun latencySuite(context: Context, spec: String = "suite=all") = send(context, ACTION_LATENCY_SUITE) { putExtra(EXTRA_LATENCY_SPEC, spec) }
        fun labelWake(context: Context, label: String) = send(context, ACTION_WAKE_DIAGNOSTIC_LABEL) { putExtra(EXTRA_WAKE_LABEL, label) }
        fun appForeground(context: Context) = send(context, ACTION_APP_FOREGROUND)

        /** Whether the service exists; going to the background only tells a running one. */
        @Volatile private var running = false

        /** Not a foreground start, and only to a running service: going to the background must not create it. */
        fun appBackground(context: Context) {
            if (running) runCatching { context.startService(Intent(context, DinaService::class.java).setAction(ACTION_APP_BACKGROUND)) }
        }
    }
}
