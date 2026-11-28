package com.kakauet.dina.ui.screens

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kakauet.dina.config.AppVariant
import com.kakauet.dina.config.DinaSettings
import com.kakauet.dina.core.PerformanceMetrics
import com.kakauet.dina.core.VoiceState
import com.kakauet.dina.core.WakeDiagnosticEvent
import com.kakauet.dina.dina
import com.kakauet.dina.tools.ShoppingCommand
import com.kakauet.dina.tools.StopwatchCommand
import com.kakauet.dina.tools.TimerCommand
import com.kakauet.dina.tools.ToolEngine
import com.kakauet.dina.tools.ToolWorld
import com.kakauet.dina.ui.ThemeMode
import com.kakauet.dina.ui.UiPreferences
import com.kakauet.dina.ui.character.CharacterDesign
import com.kakauet.dina.ui.character.DinaCharacter
import com.kakauet.dina.ui.components.ButtonStyle
import com.kakauet.dina.ui.components.Caption
import com.kakauet.dina.ui.components.CardTone
import com.kakauet.dina.ui.components.ConfirmDialog
import com.kakauet.dina.ui.components.DinaButton
import com.kakauet.dina.ui.components.DinaCard
import com.kakauet.dina.ui.components.DinaIcon
import com.kakauet.dina.ui.components.DinaSlider
import com.kakauet.dina.ui.components.EmptyState
import com.kakauet.dina.ui.components.GroupedActionRow
import com.kakauet.dina.ui.components.GroupedCard
import com.kakauet.dina.ui.components.GroupedToggleRow
import com.kakauet.dina.ui.components.Hint
import com.kakauet.dina.ui.components.InfoGroup
import com.kakauet.dina.ui.components.Metric
import com.kakauet.dina.ui.components.MetricTable
import com.kakauet.dina.ui.components.Overline
import com.kakauet.dina.ui.components.PillSwitch
import com.kakauet.dina.ui.components.ScreenScaffold
import com.kakauet.dina.ui.components.SectionHeader
import com.kakauet.dina.ui.components.SketchDivider
import com.kakauet.dina.ui.components.SketchIcon
import com.kakauet.dina.ui.components.ToggleRow
import com.kakauet.dina.ui.components.animateDinaItem
import com.kakauet.dina.ui.theme.Dina
import com.kakauet.dina.ui.widgets.AlarmCard
import com.kakauet.dina.ui.widgets.ShoppingCard
import com.kakauet.dina.ui.widgets.ShoppingComposer
import com.kakauet.dina.ui.widgets.StopwatchCard
import com.kakauet.dina.ui.widgets.TimerCard
import com.kakauet.dina.voice.DinaService
import com.kakauet.dina.voice.OrtProvider
import com.kakauet.dina.voice.VoiceChoice
import com.kakauet.dina.voice.WakeSensitivity
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private val SPANISH: Locale = Locale.forLanguageTag("es-ES")

/** Main-tab view of persistent user state (timers, alarms, stopwatch, shopping). */
@Composable
fun MyThingsBody(world: ToolWorld, modifier: Modifier = Modifier) {
    val tools = LocalContext.current.dina.tools
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Dina.spacing.gutter, end = Dina.spacing.gutter, top = Dina.spacing.xs, bottom = Dina.spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Dina.spacing.stack),
    ) {
        item(key = "subtitle") {
            Caption("Lo que Dina guarda para ti. Puedes cambiarlo aquí o por voz.")
        }
        myThingsItems(world, tools)
    }
}

/** Standalone wrapper kept for preview/direct calls. */
@Composable
fun MyThingsScreen(world: ToolWorld, onClose: () -> Unit) {
    val tools = LocalContext.current.dina.tools
    ScreenScaffold("Mis cosas", onClose, subtitle = "Lo que Dina guarda para ti. Puedes cambiarlo aquí o por voz.") {
        myThingsItems(world, tools)
    }
}

private fun LazyListScope.myThingsItems(world: ToolWorld, tools: ToolEngine) {
    item(key = "timers") { SectionHeader("Temporizadores", animateDinaItem(), icon = DinaIcon.HOURGLASS, count = world.timers.size) }
    if (world.timers.isEmpty()) item(key = "timers-empty") {
        EmptyState("Ningún temporizador", "Di «pon un temporizador de 10 minutos».", animateDinaItem(), icon = DinaIcon.HOURGLASS)
    }
    items(world.timers, key = { "timer-" + it.id }) { Box(animateDinaItem()) { TimerCard(it) } }

    item(key = "alarms") { SectionHeader("Alarmas", animateDinaItem(), icon = DinaIcon.BELL, count = world.alarms.size) }
    if (world.alarms.isEmpty()) item(key = "alarms-empty") {
        EmptyState("Ninguna alarma", "Di «pon una alarma a las 7».", animateDinaItem(), icon = DinaIcon.BELL)
    }
    items(world.alarms, key = { "alarm-" + it.id }) { Box(animateDinaItem()) { AlarmCard(it) } }

    item(key = "stopwatches") { SectionHeader("Cronómetro", animateDinaItem(), icon = DinaIcon.STOPWATCH, count = world.stopwatches.size) }
    if (world.stopwatches.isEmpty()) item(key = "stopwatches-empty") {
        EmptyState("Cuando quieras", "Empieza aquí o di «pon un cronómetro».", animateDinaItem(), icon = DinaIcon.STOPWATCH) {
            DinaButton(
                "Empezar", { tools.execute(StopwatchCommand.Start()) }, Modifier.fillMaxWidth().padding(top = Dina.spacing.m),
                icon = DinaIcon.PLAY, style = ButtonStyle.PRIMARY,
            )
        }
    }
    items(world.stopwatches, key = { "stopwatch-" + it.id }) { Box(animateDinaItem()) { StopwatchCard(it) } }

    item(key = "shopping") { SectionHeader("Lista de la compra", animateDinaItem(), icon = DinaIcon.CART, count = world.shopping.count { !it.completed }) }
    item(key = "shopping-add") { Box(animateDinaItem()) { ShoppingComposer() } }
    item(key = "shopping-list") { Box(animateDinaItem()) { ShoppingCard(world.shopping) } }
}

@Composable
fun SettingsScreen(prefs: UiPreferences, onClose: () -> Unit, onOpenDiagnostics: () -> Unit, onNewConversation: () -> Unit) {
    val context = LocalContext.current
    val graph = context.dina
    val settings = graph.settings
    var confirm by remember { mutableStateOf<Confirmation?>(null) }
    fun changed(block: DinaSettings.() -> Unit) {
        settings.block()
        DinaService.settingsChanged(context)
    }
    val exactAlarms = context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    val notifications = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    ScreenScaffold("Ajustes", onClose) {
        if (!exactAlarms || !notifications) {
            section("Permisos", DinaIcon.BELL)
            item {
                DinaCard(tone = CardTone.WARM) {
                    Overline("Atención necesaria", color = Dina.colors.onWarm)
                    Caption(
                        "Sin estos permisos, las alarmas y los temporizadores pueden sonar tarde o sin aviso.",
                        Modifier.padding(top = Dina.spacing.xs),
                        color = Dina.colors.onWarm,
                    )
                    Column(Modifier.padding(top = Dina.spacing.m), verticalArrangement = Arrangement.spacedBy(Dina.spacing.s)) {
                        if (!notifications) DinaButton("Permitir notificaciones", {
                            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                        }, Modifier.fillMaxWidth(), icon = DinaIcon.BELL, style = ButtonStyle.WARM)
                        if (!exactAlarms) DinaButton("Permitir alarmas exactas", {
                            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                        }, Modifier.fillMaxWidth(), icon = DinaIcon.CLOCK, style = ButtonStyle.WARM)
                    }
                }
            }
        }

        section("Escucha", DinaIcon.MIC)
        item {
            GroupedCard {
                GroupedToggleRow("Dina activa", "Escucha la palabra «Dina» mientras la app está abierta.", settings.dinaActive) { changed { dinaActive = it } }
                SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX))
                GroupedToggleRow("Escuchar en segundo plano", "Sigue escuchando al salir de la app, con una notificación fija.", settings.backgroundListening) { changed { backgroundListening = it } }
                SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX))
                GroupedToggleRow("Con la pantalla apagada", "Solo con la escucha en segundo plano. Gasta más batería.", settings.listenScreenOff) { changed { listenScreenOff = it } }
                SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX))
                GroupedToggleRow(
                    "Reconocimiento con Moonshine",
                    "Por defecto usa el reconocimiento sin conexión de Android. Moonshine funciona dentro de Dina (+65 MB).",
                    settings.moonshineStt,
                ) { changed { moonshineStt = it } }
            }
        }
        item {
            GroupedCard {
                Column(Modifier.padding(horizontal = Dina.spacing.cardX, vertical = Dina.spacing.m)) {
                    Overline("Sensibilidad", color = Dina.colors.inkMuted)
                    Spacer(Modifier.height(Dina.spacing.s))
                    SettingChoice(WakeSensitivity.entries.reversed().map { it.name to it.label }, settings.wakeSensitivity.name) { name ->
                        changed { wakeSensitivity = WakeSensitivity.valueOf(name) }
                    }
                    Caption("Alta te oye mejor de lejos; Baja reduce activaciones por error.", Modifier.padding(top = Dina.spacing.s))
                }
                SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX))
                GroupedSliderRow("Tiempo para seguir hablando", settings.followUpTimeoutMs / 1000f, 3f..12f, { "${it.toInt()} s" }, steps = 8) {
                    changed { followUpTimeoutMs = it.toLong() * 1_000L }
                }
            }
        }

        section("Voz", DinaIcon.SPEAKER)
        item {
            GroupedCard {
                GroupedToggleRow("Responder por voz", "Dina dice la respuesta en voz alta.", settings.respondByVoice) { changed { respondByVoice = it } }
                SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX))
                Column(Modifier.padding(horizontal = Dina.spacing.cardX, vertical = Dina.spacing.m)) {
                    Overline("Motor de voz", color = Dina.colors.inkMuted)
                    Spacer(Modifier.height(Dina.spacing.s))
                    SettingChoice(VoiceChoice.entries.map { it.id to it.label }, settings.voice.id) { id -> changed { voiceId = id } }
                    Caption("Supertonic suena más natural; Piper responde antes en móviles lentos.", Modifier.padding(top = Dina.spacing.s))
                    if (AppVariant.stepChoices.size > 1) {
                        Spacer(Modifier.height(Dina.spacing.m))
                        SettingChoice(AppVariant.stepChoices.map { it.steps.toString() to it.label }, settings.supertonicSteps.toString()) { steps ->
                            changed { supertonicSteps = steps.toInt() }
                        }
                        Caption("Natural: voz más pulida. Rápida: empieza antes (recomendado ${AppVariant.defaultSteps} pasos).", Modifier.padding(top = Dina.spacing.s))
                    } else {
                        Caption("Dina Lite usa ${AppVariant.defaultSteps} pasos para responder antes en móviles modestos.", Modifier.padding(top = Dina.spacing.xs))
                    }
                }
                SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX))
                GroupedSliderRow("Volumen de Dina", settings.voiceVolume * 100f, 0f..100f, { "${it.toInt()} %" }) {
                    changed { voiceVolume = it / 100f }
                }
            }
        }

        section("Apariencia", DinaIcon.SPARK)
        item { CharacterPicker(prefs.character, prefs::updateCharacter) }
        item { Hint("El icono de la app cambia con el personaje al salir de Dina.") }
        item {
            DinaCard(padding = PaddingValues(horizontal = Dina.spacing.cardX, vertical = Dina.spacing.m)) {
                Overline("Tema", color = Dina.colors.inkMuted)
                Spacer(Modifier.height(Dina.spacing.s))
                PillSwitch(
                    ThemeMode.entries.map { it.label to null },
                    prefs.theme.ordinal,
                    { prefs.updateTheme(ThemeMode.entries[it]) },
                    Modifier.fillMaxWidth(),
                )
            }
        }

        section("Conversación", DinaIcon.CHAT)
        item {
            GroupedCard {
                GroupedToggleRow("Mostrar la hora", "Añade la hora a los mensajes del modo texto.", settings.showTimestamps) { changed { showTimestamps = it } }
                SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX))
                GroupedActionRow(
                    "Nueva conversación",
                    "Dina olvida lo hablado; tus alarmas, temporizadores y listas se mantienen.",
                    icon = DinaIcon.REFRESH,
                    onClick = onNewConversation,
                )
            }
        }

        section("Datos", DinaIcon.LIST)
        item {
            val bytes = File(context.filesDir, "models").takeIf(File::exists)?.walkTopDown()?.filter(File::isFile)?.sumOf(File::length) ?: 0L
            GroupedCard {
                Column(Modifier.fillMaxWidth().padding(horizontal = Dina.spacing.cardX, vertical = Dina.spacing.m)) {
                    Text("Espacio de los modelos", style = Dina.type.bodyStrong, color = Dina.colors.ink)
                    Caption(if (bytes <= 0) "Se calcula cuando estén listos" else String.format(SPANISH, "%.0f MB", bytes / 1024.0 / 1024.0), Modifier.padding(top = Dina.spacing.xxs))
                }
                SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX))
                GroupedActionRow("Vaciar la lista de la compra", icon = DinaIcon.TRASH, destructive = true) {
                    confirm = Confirmation("¿Vaciar la lista?", "Se borrarán todas las cosas de la lista de la compra.", "Vaciar") { graph.tools.execute(ShoppingCommand.Clear) }
                }
                SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX))
                GroupedActionRow("Cancelar los temporizadores", icon = DinaIcon.TRASH, destructive = true) {
                    confirm = Confirmation("¿Cancelar los temporizadores?", "Se cancelarán todos los temporizadores, también los que están en pausa.", "Cancelarlos") { graph.tools.execute(TimerCommand.CancelAll) }
                }
            }
        }

        section("Acerca de Dina", DinaIcon.SPARK)
        item {
            val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
            GroupedCard {
                val rows = listOf(
                    "Versión" to "${version ?: "—"} · ${AppVariant.label}",
                    "Modelo" to graph.brainSpec.displayName,
                    "Reconocimiento de voz" to if (settings.moonshineStt) "Moonshine Spanish Base, dentro de Dina" else "Android, sin conexión",
                    "Voz" to settings.voice.detail,
                    "Privacidad" to "Todo funciona en el móvil: Dina no tiene permiso de Internet y no guarda audio.",
                    "Licencias" to "Tipografía Plus Jakarta Sans (SIL Open Font License 1.1). Voz Supertonic 3 de Supertone (BigScience OpenRAIL-M).",
                )
                rows.forEachIndexed { index, (title, detail) ->
                    if (index > 0) SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX))
                    Column(Modifier.fillMaxWidth().padding(horizontal = Dina.spacing.cardX, vertical = Dina.spacing.m)) {
                        Text(title, style = Dina.type.bodyStrong, color = Dina.colors.ink)
                        Caption(detail, Modifier.padding(top = Dina.spacing.xxs))
                    }
                }
                SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX))
                GroupedActionRow(
                    "Diagnóstico",
                    "Tiempos del modelo, voz y registro de «Dina».",
                    icon = DinaIcon.GEAR,
                    onClick = onOpenDiagnostics,
                )
            }
        }
    }
    confirm?.let { action ->
        ConfirmDialog(action.title, action.message, action.confirmLabel, { action.run() }) { confirm = null }
    }
}

private class Confirmation(val title: String, val message: String, val confirmLabel: String, val run: () -> Unit)

@Composable
private fun CharacterPicker(selected: CharacterDesign, onSelect: (CharacterDesign) -> Unit) {
    val c = Dina.colors
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Dina.spacing.m)) {
        CharacterDesign.entries.forEach { design ->
            val active = design == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(Dina.shapes.card)
                    .background(if (active) c.accentSoft else c.surface, Dina.shapes.card)
                    .border(if (active) 2.dp else Dina.sizes.stroke, if (active) c.accent else c.line, Dina.shapes.card)
                    .selectable(active, role = Role.RadioButton) { onSelect(design) }
                    .padding(horizontal = Dina.spacing.m, vertical = Dina.spacing.m + Dina.spacing.xxs),
            ) {
                if (active) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .size(22.dp)
                            .background(c.accent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        SketchIcon(DinaIcon.CHECK, null, tint = c.onAccent, size = 13.dp)
                    }
                }
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    DinaCharacter(VoiceState.IDLE, Modifier.size(Dina.sizes.characterCard), design = design, animated = active, describe = false)
                    Text(design.label, Modifier.padding(top = Dina.spacing.xs), style = Dina.type.heading, color = c.ink)
                    Caption(design.pitch, Modifier.padding(top = Dina.spacing.xxs), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
fun DiagnosticsScreen(metrics: PerformanceMetrics, wake: WakeDiagnosticEvent?, debugError: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val latency = latencyRows(metrics)
    val detail = metricRows(metrics)
    val wakeRows = wake?.let { event ->
        val time = DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(event.timestampMs))
        buildList {
            add(Metric("Confianza", String.format(SPANISH, "%.4f", event.confidence)))
            add(Metric("Umbral", String.format(SPANISH, "%.2f", event.threshold)))
            add(Metric("Decisión", if (event.detected) "activada" else "casi (no activada)", strong = true))
            add(Metric("Hora", time))
            event.label?.let { add(Metric("Marcado", if (it == "positive") "era «Dina»" else "no lo era")) }
        }
    }
    val wakeText = wakeRows?.let(::asText) ?: "Activa «Registrar intentos» y di «Dina»."
    val settings = context.dina.settings
    fun changed(block: DinaSettings.() -> Unit) {
        settings.block()
        DinaService.settingsChanged(context)
    }
    ScreenScaffold("Diagnóstico", onClose, subtitle = "Medidas de la última respuesta en este móvil.") {
        item { DinaButton("Medir una respuesta", { DinaService.benchmark(context) }, Modifier.fillMaxWidth(), icon = DinaIcon.PLAY, style = ButtonStyle.PRIMARY) }
        item { Hint("Dina responde a «¿Qué hora es?» en voz alta y mide cada etapa.") }
        if (metrics.transcriptToFirstAudioMs != null) {
            item { DiagnosticsSummary(metrics) }
        }
        item {
            DinaCard {
                Overline("Tiempo hasta la voz")
                MetricTable(latency, Modifier.padding(top = Dina.spacing.s))
            }
        }
        item {
            DinaCard {
                Overline("Detalle técnico")
                MetricTable(detail, Modifier.padding(top = Dina.spacing.s))
            }
        }
        item { SectionHeader("Rendimiento", Modifier.padding(top = Dina.spacing.s), icon = DinaIcon.GEAR) }
        item {
            GroupedCard {
                GroupedSliderRow("Hilos del modelo", settings.llmThreads.toFloat(), 2f..8f, { "${it.toInt()} hilos" }, steps = 5) { changed { llmThreads = it.toInt() } }
                SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX))
                GroupedSliderRow("Hilos de la voz", settings.voiceThreads.toFloat(), 1f..8f, { "${it.toInt()} hilos" }, steps = 6) { changed { voiceThreads = it.toInt() } }
                SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX))
                Column(Modifier.padding(horizontal = Dina.spacing.cardX, vertical = Dina.spacing.m)) {
                    Overline("Motor de Supertonic", color = Dina.colors.inkMuted)
                    Spacer(Modifier.height(Dina.spacing.s))
                    SettingChoice(OrtProvider.entries.map { it.name to it.label }, settings.voiceProvider.name) { name -> changed { voiceProvider = OrtProvider.valueOf(name) } }
                    Caption("Cambiar los hilos o el motor recarga la voz; compara «Primera síntesis».", Modifier.padding(top = Dina.spacing.s))
                }
            }
        }
        item { SectionHeader("Palabra «Dina»", Modifier.padding(top = Dina.spacing.s), icon = DinaIcon.MIC) }
        item { ToggleRow("Registrar intentos", "Guarda la confianza de cada activación y de cada casi activación, nunca audio.", settings.wakeDiagnosticEnabled) { changed { wakeDiagnosticEnabled = it } } }
        item {
            DinaCard {
                Overline("Último intento")
                if (wakeRows != null) MetricTable(wakeRows, Modifier.padding(vertical = Dina.spacing.s))
                else Caption(wakeText, Modifier.padding(vertical = Dina.spacing.s))
                Row(horizontalArrangement = Arrangement.spacedBy(Dina.spacing.s)) {
                    val label = wake?.label
                    DinaButton(
                        "Era «Dina»",
                        { DinaService.labelWake(context, "positive") },
                        Modifier.weight(1f),
                        icon = DinaIcon.CHECK,
                        style = if (label == "positive") ButtonStyle.PRIMARY else ButtonStyle.SECONDARY,
                        enabled = wake != null,
                    )
                    DinaButton(
                        "No lo era",
                        { DinaService.labelWake(context, "negative") },
                        Modifier.weight(1f),
                        icon = DinaIcon.CLOSE,
                        style = if (label == "negative") ButtonStyle.PRIMARY else ButtonStyle.SECONDARY,
                        enabled = wake != null,
                    )
                }
            }
        }
        if (debugError.isNotBlank()) item {
            DinaCard(tone = CardTone.WARM) {
                Overline("Último error", color = Dina.colors.onWarm)
                Text(debugError, Modifier.padding(top = Dina.spacing.s - Dina.spacing.xxs), style = Dina.type.mono, color = Dina.colors.onWarm)
            }
        }
        item {
            DinaButton("Copiar diagnóstico", {
                val events = File(context.filesDir, "wakeword-diagnostics/events.jsonl").takeIf(File::isFile)?.readText()?.takeLast(30_000).orEmpty()
                val content = listOf(asText(latency), asText(detail), wakeText, debugError, events).filter(String::isNotBlank).joinToString("\n\n")
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Diagnóstico de Dina", content))
            }, Modifier.fillMaxWidth(), icon = DinaIcon.LIST)
        }
    }
}

@Composable
private fun DiagnosticsSummary(m: PerformanceMetrics) {
    val c = Dina.colors
    fun ms(value: Double?) = value?.let { "%.0f ms".format(it) } ?: "—"
    DinaCard(tone = CardTone.ACCENT) {
        Overline("Resumen de la última respuesta", color = c.onAccentSoft)
        Spacer(Modifier.height(Dina.spacing.s))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Column {
                Text(ms(m.transcriptToFirstAudioMs), style = Dina.type.numberSmall, color = c.accent)
                Caption("Hasta la primera voz", color = c.onAccentSoft)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(m.tokensPerSecond?.let { "%.1f tok/s".format(it) } ?: "—", style = Dina.type.heading, color = c.ink)
                Caption(ms(m.firstSynthesisMs) + " síntesis", color = c.onAccentSoft)
            }
        }
    }
}

@Composable
private fun SettingChoice(options: List<Pair<String, String>>, initial: String, onChange: (String) -> Unit) {
    var selected by remember(initial) { mutableStateOf(options.indexOfFirst { it.first == initial }.coerceAtLeast(0)) }
    PillSwitch(options.map { it.second to null }, selected, { selected = it; onChange(options[it].first) }, Modifier.fillMaxWidth())
}

private fun LazyListScope.section(title: String, icon: DinaIcon) = item { SectionHeader(title, Modifier.padding(top = Dina.spacing.s), icon = icon) }

@Composable
private fun GroupedSliderRow(
    title: String,
    initial: Float,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    steps: Int = 0,
    onCommit: (Float) -> Unit,
) {
    var value by remember(initial) { mutableFloatStateOf(initial.coerceIn(range)) }
    Column(Modifier.padding(horizontal = Dina.spacing.cardX, vertical = Dina.spacing.m)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = Dina.type.bodyStrong, color = Dina.colors.ink)
            Text(format(value), style = Dina.type.label, color = Dina.colors.accent)
        }
        DinaSlider(value, { value = it }, range, steps = steps, onValueChangeFinished = { onCommit(value) })
    }
}

private fun latencyRows(m: PerformanceMetrics): List<Metric> {
    fun ms(value: Double?) = value?.let { "%.0f\u00A0ms".format(it) } ?: "—"
    val prefill = if (m.tokenizationMs == null && m.prefillMs == null) null else (m.tokenizationMs ?: 0.0) + (m.prefillMs ?: 0.0)
    val rest = if (m.turnWaitMs == null && m.turnBookkeepingMs == null) null else (m.turnWaitMs ?: 0.0) + (m.turnBookkeepingMs ?: 0.0)
    return listOf(
        "Petición" to ms(m.sttFinalToPromptReadyMs),
        "Lectura del modelo" to ms(prefill) + (m.promptTokens?.let { " · ${m.reusedPromptTokens ?: 0}/$it en caché" } ?: ""),
        "Escritura del modelo" to ms(m.decodeMs) + (m.completionTokens?.let { " · $it tokens" } ?: ""),
        "Motor y respuesta" to ms(m.toolMs),
        "Resto" to ms(rest),
        "Primera síntesis" to ms(m.firstSynthesisMs) + (m.sentences?.let { " · $it frases" } ?: ""),
        "  por etapas" to if (m.ttsEstimatorMs == null) "—" else
            "duración ${ms(m.ttsDurationMs)} · codificador ${ms(m.ttsEncoderMs)} · estimador ${ms(m.ttsEstimatorMs)} · vocoder ${ms(m.ttsVocoderMs)}",
        "Silencio recortado al inicio" to ms(m.ttsLeadTrimmedMs),
        "Inicio del audio" to ms(m.audioStartMs),
        "Total" to ms(m.transcriptToFirstAudioMs),
        "Huecos entre frases" to ms(m.ttsGapMs),
        "Caché de la voz" to (m.ttsCachedSentences?.let { n -> "$n de ${m.sentences ?: n} frases" + (m.ttsCacheReadMs?.let { " · lectura ${ms(it)}" } ?: "") } ?: "—"),
        "Fin del audio visto por" to m.audioEndClock.ifBlank { "—" },
        "Preparado mientras hablas" to ms(m.prepareMs),
        "Voz" to m.voice.ifBlank { "—" },
        "Variante" to m.variant.ifBlank { "—" },
    ).map { (label, value) -> Metric(label.trim(), value, strong = label == "Total", indent = label.startsWith(" ")) }
}

private fun metricRows(m: PerformanceMetrics): List<Metric> {
    fun ms(value: Double?) = value?.let { "%.0f\u00A0ms".format(it) } ?: "—"
    return listOf(
        "«Dina» → activación" to ms(m.wakeToActivationMs),
        "Fin de tu voz → detección" to ms(m.voiceEndToVadMs),
        "Detección → texto" to ms(m.vadToSttFinalMs),
        "Fin de tu voz → texto" to ms(m.endOfSpeechToTranscriptMs),
        "Texto → petición lista" to ms(m.sttFinalToPromptReadyMs),
        "Tokenización" to ms(m.tokenizationMs),
        "Lectura del modelo" to ms(m.prefillMs),
        "Hasta el primer token" to ms(m.timeToFirstTokenMs),
        "Texto → primer token" to ms(m.sttToFirstTokenMs),
        "Generación" to ms(m.generationMs),
        "Velocidad" to (m.tokensPerSecond?.let { "%.1f tokens/s".format(it) } ?: "—"),
        "Motor" to ms(m.toolMs),
        "Carga del reconocimiento" to ms(m.sttInitMs),
        "Carga de la voz" to ms(m.ttsInitMs),
        "Calentamiento de la voz" to ms(m.ttsWarmupMs),
        "Salida de audio" to ms(m.audioTrackInitMs),
        "Síntesis de voz" to ms(m.ttsMs),
        "Respuesta → primer audio" to ms(m.ttsToFirstAudioMs),
        "RTF de la voz" to (m.ttsRtf?.let { "%.3f".format(it) } ?: "—"),
        "Fin de tu voz → audio" to ms(m.endOfSpeechToFirstAudioMs),
        "RAM (PSS)" to (m.ramMb?.let { "%.0f MB".format(it) } ?: "—"),
        "Temperatura" to (m.cpuTemperatureC?.let { "%.1f °C".format(it) } ?: "no disponible"),
        "CPU aproximada" to (m.cpuPercent?.let { "%.0f %%".format(it) } ?: "—"),
        "Contexto" to "${m.promptTokens ?: 0} de entrada (${m.reusedPromptTokens ?: 0} en caché) · ${m.completionTokens ?: 0} de salida",
        "Tamaño del modelo" to (m.modelBytes?.let { "%.1f MB".format(it / 1024.0 / 1024.0) } ?: "—"),
        "Motor de inferencia" to m.backend,
        "Carga del modelo" to ms(m.modelLoadMs),
    ).map { (label, value) -> Metric(label, value) }
}

private fun asText(rows: List<Metric>) = rows.joinToString("\n") { (if (it.indent) "  " else "") + "${it.label}: ${it.value}" }
