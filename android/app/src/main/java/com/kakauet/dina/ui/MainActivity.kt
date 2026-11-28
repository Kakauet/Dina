package com.kakauet.dina.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kakauet.dina.core.VoiceState
import com.kakauet.dina.dina
import com.kakauet.dina.ui.character.LocalCharacterDesign
import com.kakauet.dina.ui.components.MainTab
import com.kakauet.dina.ui.components.slideBetween
import com.kakauet.dina.ui.screens.DiagnosticsScreen
import com.kakauet.dina.ui.screens.HomeScreen
import com.kakauet.dina.ui.screens.HomeUiState
import com.kakauet.dina.ui.screens.SettingsScreen
import com.kakauet.dina.ui.theme.Dina
import com.kakauet.dina.ui.theme.DinaTheme
import com.kakauet.dina.ui.theme.LightMeadow
import com.kakauet.dina.ui.theme.NightMeadow
import com.kakauet.dina.ui.theme.rememberSystemReducedMotion
import com.kakauet.dina.voice.DinaService

class MainActivity : ComponentActivity() {
    private var micGranted by mutableStateOf(false)
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val granted = grants[Manifest.permission.RECORD_AUDIO] == true
        micGranted = granted
        if (granted) {
            DinaService.start(this)
            dispatchLatencyIntent(intent)
        } else {
            dina.store.setState(VoiceState.ERROR, "Dina necesita el micrófono. Puedes darle permiso en los ajustes de Android.")
        }
    }
    private val prefs by lazy { UiPreferences(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        micGranted = hasMicrophone()
        setContent {
            val dark = when (prefs.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            DinaTheme(if (dark) NightMeadow else LightMeadow, reducedMotion = rememberSystemReducedMotion()) {
                CompositionLocalProvider(LocalCharacterDesign provides prefs.character) { DinaApp(prefs, micGranted) }
            }
        }
        if (micGranted) {
            DinaService.start(this)
            if (savedInstanceState == null) dispatchLatencyIntent(intent)
        } else {
            permissions.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (micGranted) dispatchLatencyIntent(intent)
    }

    private fun dispatchLatencyIntent(intent: Intent?) {
        val spec = intent?.getStringExtra(DinaService.EXTRA_LATENCY_SPEC) ?: return
        intent.removeExtra(DinaService.EXTRA_LATENCY_SPEC)
        DinaService.latencySuite(this, spec)
    }

    /** The launcher icon follows the chosen character; switching it while visible can close the app. */
    override fun onStop() {
        super.onStop()
        LauncherIcon.apply(this, prefs.character)
    }

    private fun hasMicrophone() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
}

/** Screens by depth: going deeper slides forward, going back slides back. */
private enum class Screen(val depth: Int) { MAIN(0), SETTINGS(1), DIAGNOSTICS(2) }

@Composable
private fun DinaApp(prefs: UiPreferences, micGranted: Boolean) {
    val context = LocalContext.current
    val graph = context.dina
    val session by graph.store.session.collectAsStateWithLifecycle()
    val messages by graph.store.messages.collectAsStateWithLifecycle()
    val world by graph.tools.state.collectAsStateWithLifecycle()
    val audioLevel = graph.store.audioLevel.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
    var tab by rememberSaveable { mutableStateOf(MainTab.VOICE) }
    var voiceModeActive by rememberSaveable { mutableStateOf(true) }
    val currentVoiceActive by rememberUpdatedState(voiceModeActive)
    val lifecycleOwner = LocalLifecycleOwner.current
    val motion = Dina.motion

    // Keep text-mode pause intact if the service restarts on foreground or after process recreation.
    DisposableEffect(lifecycleOwner, micGranted) {
        if (!micGranted) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START && !currentVoiceActive) DinaService.pauseVoice(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = screen != Screen.MAIN || tab != MainTab.VOICE) {
        when (screen) {
            Screen.DIAGNOSTICS -> screen = Screen.SETTINGS
            Screen.SETTINGS -> screen = Screen.MAIN
            Screen.MAIN -> {
                tab = MainTab.VOICE
                if (!voiceModeActive) {
                    voiceModeActive = true
                    if (micGranted) DinaService.resumeVoice(context)
                }
            }
        }
    }

    AnimatedContent(
        screen,
        transitionSpec = { slideBetween(motion, forward = targetState.depth > initialState.depth) },
        label = "screen",
    ) { current ->
        when (current) {
            Screen.MAIN -> HomeScreen(
                state = HomeUiState(session, messages, world, graph.settings.showTimestamps),
                audioLevel = audioLevel,
                tab = tab,
                onTabChange = { next ->
                    tab = next
                    when (next) {
                        MainTab.VOICE -> {
                            voiceModeActive = true
                            if (micGranted) DinaService.resumeVoice(context)
                        }
                        MainTab.CHAT -> {
                            voiceModeActive = false
                            if (micGranted) DinaService.pauseVoice(context)
                        }
                        MainTab.THINGS -> graph.tools.refresh()
                    }
                },
                onOpenSettings = { screen = Screen.SETTINGS },
                onSend = { text ->
                    val currentSession = graph.store.session.value
                    when {
                        !currentSession.ready -> { Toast.makeText(context, "Dina aún se está preparando.", Toast.LENGTH_SHORT).show(); false }
                        currentSession.state.busy -> { Toast.makeText(context, "Espera a que Dina termine de responder.", Toast.LENGTH_SHORT).show(); false }
                        else -> { DinaService.sendText(context, text); true }
                    }
                },
                onNewConversation = { DinaService.newConversation(context) },
                onRetry = { DinaService.retry(context) },
            )
            Screen.SETTINGS -> SettingsScreen(
                prefs = prefs,
                onClose = { screen = Screen.MAIN },
                onOpenDiagnostics = { screen = Screen.DIAGNOSTICS },
                onNewConversation = { DinaService.newConversation(context) },
            )
            Screen.DIAGNOSTICS -> {
                val metrics by graph.store.metrics.collectAsStateWithLifecycle()
                val wake by graph.store.wakeDiagnostic.collectAsStateWithLifecycle()
                DiagnosticsScreen(metrics, wake, session.debugError, onClose = { screen = Screen.SETTINGS })
            }
        }
    }
}
