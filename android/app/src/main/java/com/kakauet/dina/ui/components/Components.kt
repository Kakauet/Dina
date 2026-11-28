package com.kakauet.dina.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kakauet.dina.core.VoiceState
import com.kakauet.dina.ui.theme.Dina

/** Card look: plain (crisp surface), accent (soft emerald) or warm (coral alert). */
enum class CardTone { PLAIN, ACCENT, WARM }

@Composable
fun DinaCard(
    modifier: Modifier = Modifier,
    tone: CardTone = CardTone.PLAIN,
    padding: PaddingValues = PaddingValues(horizontal = Dina.spacing.cardX, vertical = Dina.spacing.cardY),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Dina.colors
    val motion = Dina.motion
    val fill by animateColorAsState(
        when (tone) { CardTone.PLAIN -> c.surface; CardTone.ACCENT -> c.accentSoft; CardTone.WARM -> c.warmSoft },
        motion.tween(motion.standard), label = "card",
    )
    val outline = when (tone) {
        CardTone.PLAIN -> c.line
        CardTone.ACCENT -> c.accent.copy(alpha = 0.28f)
        CardTone.WARM -> c.warm.copy(alpha = 0.42f)
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(Dina.shapes.card)
            .background(fill, Dina.shapes.card)
            .border(Dina.sizes.stroke, outline, Dina.shapes.card)
            .padding(padding),
        content = content,
    )
}

/**
 * Clean container that groups multiple rows under a single bordered surface with subtle dividers,
 * avoiding heavy stacks of isolated single-setting boxes.
 */
@Composable
fun GroupedCard(
    modifier: Modifier = Modifier,
    tone: CardTone = CardTone.PLAIN,
    content: @Composable ColumnScope.() -> Unit,
) {
    DinaCard(modifier, tone = tone, padding = PaddingValues(vertical = Dina.spacing.xs), content = content)
}

@Composable
fun Overline(text: String, modifier: Modifier = Modifier, color: Color = Dina.colors.accent) {
    Text(text.uppercase(), modifier, style = Dina.type.overline, color = color)
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier, color: Color = Dina.colors.inkMuted, textAlign: TextAlign? = null, maxLines: Int = Int.MAX_VALUE) {
    Text(text, modifier, style = Dina.type.caption, color = color, textAlign = textAlign, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** A note under a card or control, lined up with the text inside cards. */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Caption(text, modifier.padding(horizontal = Dina.spacing.s))
}

/**
 * One line that shrinks its font (down to [minSize]) instead of wrapping or clipping.
 */
@Composable
fun FitText(text: String, style: TextStyle, color: () -> Color, modifier: Modifier = Modifier, minSize: TextUnit = Dina.type.fitMin) {
    BasicText(
        text,
        modifier,
        style = style,
        maxLines = 1,
        softWrap = false,
        color = color,
        autoSize = TextAutoSize.StepBased(minFontSize = minSize, maxFontSize = style.fontSize, stepSize = 0.5.sp),
    )
}

enum class ButtonStyle { PRIMARY, SECONDARY, WARM, DANGER, GHOST }

private class ButtonColors(val fill: Color, val content: Color, val outline: Color?)

@Composable
private fun buttonColors(style: ButtonStyle, enabled: Boolean): ButtonColors {
    val c = Dina.colors
    if (!enabled) return ButtonColors(c.surfaceAlt, c.inkMuted.copy(alpha = 0.65f), null)
    return when (style) {
        ButtonStyle.PRIMARY -> ButtonColors(c.accent, c.onAccent, null)
        ButtonStyle.SECONDARY -> ButtonColors(c.surfaceAlt, c.ink, c.line.takeIf { !c.isDark })
        ButtonStyle.WARM -> ButtonColors(c.warm, c.onWarmFill, null)
        ButtonStyle.DANGER -> ButtonColors(c.dangerSoft, c.danger, null)
        ButtonStyle.GHOST -> ButtonColors(Color.Transparent, c.accent, null)
    }
}

/** Crisp pill button with spring press feedback and 48 dp minimum touch target. */
@Composable
fun DinaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: DinaIcon? = null,
    vectorIcon: ImageVector? = null,
    style: ButtonStyle = ButtonStyle.SECONDARY,
    enabled: Boolean = true,
) {
    val colors = buttonColors(style, enabled)
    PressableSurface(onClick, colors, modifier.heightIn(min = Dina.spacing.touch), enabled, radius = 50.dp, role = Role.Button) {
        Row(
            Modifier.padding(horizontal = Dina.spacing.l, vertical = Dina.spacing.s),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (vectorIcon != null) {
                Icon(vectorIcon, null, Modifier.size(Dina.sizes.icon), tint = colors.content)
                Spacer(Modifier.width(Dina.spacing.iconGap))
            } else if (icon != null) {
                SketchIcon(icon, null, tint = colors.content, size = Dina.sizes.icon)
                Spacer(Modifier.width(Dina.spacing.iconGap))
            }
            FitText(text, Dina.type.label, { colors.content })
        }
    }
}

/** Clean round icon-only button (48 dp touch target). */
@Composable
fun RoundIconButton(
    icon: DinaIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.SECONDARY,
    enabled: Boolean = true,
    size: Dp = Dina.spacing.touch,
) {
    val colors = buttonColors(style, enabled)
    PressableSurface(onClick, colors, modifier.size(size).semantics { this.contentDescription = contentDescription }, enabled, radius = size / 2, role = Role.Button) {
        SketchIcon(icon, null, Modifier.align(Alignment.Center), tint = colors.content, size = size * 0.44f)
    }
}

@Composable
private fun PressableSurface(
    onClick: () -> Unit,
    colors: ButtonColors,
    modifier: Modifier,
    enabled: Boolean,
    radius: Dp,
    role: Role,
    content: @Composable BoxScope.() -> Unit,
) {
    val motion = Dina.motion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed && enabled) 1f else 0f, motion.spring(motion.snappy), label = "press")
    val shape = RoundedCornerShape(radius)
    Box(
        modifier
            .graphicsLayer {
                val s = 1f - 0.03f * press
                scaleX = s
                scaleY = s
                alpha = if (enabled) 1f - 0.12f * press else 0.72f
            }
            .clip(shape)
            .background(colors.fill, shape)
            .then(if (colors.outline != null) Modifier.border(Dina.sizes.stroke, colors.outline, shape) else Modifier)
            .clickable(interaction, indication = null, enabled = enabled, role = role, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Equal-width actions; the first one is the main action unless styles say otherwise. */
class Action(val label: String, val onClick: () -> Unit, val icon: DinaIcon? = null, val style: ButtonStyle = ButtonStyle.SECONDARY)

/** [compact] drops the icons, for narrow cards. */
@Composable
fun ActionRow(vararg actions: Action, modifier: Modifier = Modifier, compact: Boolean = false) {
    Row(modifier.fillMaxWidth().padding(top = Dina.spacing.m), horizontalArrangement = Arrangement.spacedBy(Dina.spacing.s)) {
        actions.forEach { DinaButton(it.label, it.onClick, Modifier.weight(1f), icon = it.icon.takeUnless { compact }, style = it.style) }
    }
}

/** Clean iOS/Modern Android segmented pill with an elevated sliding thumb. */
@Composable
fun PillSwitch(options: List<Pair<String, DinaIcon?>>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Dina.colors
    val motion = Dina.motion
    val position by animateFloatAsState(selected.toFloat(), motion.spring(motion.snappy), label = "pill")
    val thumbFill = if (c.isDark) c.surfaceSunken else c.surface
    val thumbLine = if (c.isDark) c.lineStrong.copy(alpha = 0.5f) else c.line
    val inset = Dina.spacing.xs
    Row(
        modifier
            .clip(Dina.shapes.pill)
            .background(c.surfaceAlt, Dina.shapes.pill)
            .border(Dina.sizes.stroke, c.line.copy(alpha = 0.75f), Dina.shapes.pill)
            .padding(inset)
            .drawWithCache {
                val w = size.width / options.size
                val pillRadius = CornerRadius(size.height / 2f)
                val border = Stroke(width = 1.dp.toPx())
                onDrawBehind {
                    val left = w * position
                    drawRoundRect(thumbFill, topLeft = Offset(left, 0f), size = Size(w, size.height), cornerRadius = pillRadius)
                    drawRoundRect(thumbLine, topLeft = Offset(left, 0f), size = Size(w, size.height), cornerRadius = pillRadius, style = border)
                }
            }
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, (label, icon) ->
            val active = index == selected
            val tint by animateColorAsState(if (active) c.accent else c.inkMuted, motion.tween(motion.standard), label = "pillText")
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = Dina.spacing.touch - inset * 2)
                    .selectable(active, role = Role.Tab, onClick = { onSelect(index) })
                    .padding(horizontal = Dina.spacing.s),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    SketchIcon(icon, null, tint = tint, size = Dina.sizes.iconSmall)
                    Spacer(Modifier.width(Dina.spacing.iconGap - Dina.spacing.xxs))
                }
                FitText(label, Dina.type.label, { tint })
            }
        }
    }
}

/** Modern chat bubble: clean asymmetric rounded corners without pointy tails. */
@Composable
fun SpeechBubble(mine: Boolean, tail: Tail, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = Dina.colors
    val fill = if (mine) c.userBubble else c.dinaBubble
    val outline = if (mine) null else c.line
    val textInk = if (mine) c.onUserBubble else c.ink
    CompositionLocalProvider(LocalContentColor provides textInk) {
        Column(
            modifier
                .sketchBackground(
                    fill = fill,
                    outline = outline,
                    shadow = null,
                    radius = Dina.shapes.bubbleRadius,
                    tail = tail,
                )
                .padding(horizontal = Dina.spacing.l, vertical = Dina.spacing.m),
            content = content,
        )
    }
}

/** Clean capsule text field. */
@Composable
fun DinaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    label: String = placeholder,
) {
    val c = Dina.colors
    val shape = RoundedCornerShape(24.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.heightIn(min = Dina.sizes.field).semantics { contentDescription = label },
        singleLine = singleLine,
        maxLines = maxLines,
        textStyle = Dina.type.body.copy(color = c.ink),
        cursorBrush = SolidColor(c.accent),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        decorationBox = { field ->
            Box(
                Modifier
                    .heightIn(min = Dina.sizes.field)
                    .clip(shape)
                    .background(if (c.isDark) c.surfaceAlt else c.surface, shape)
                    .border(Dina.sizes.stroke, c.lineStrong.copy(alpha = 0.7f), shape)
                    .padding(horizontal = Dina.spacing.l, vertical = Dina.spacing.m),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Text(placeholder, style = Dina.type.body, color = c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                field()
            }
        },
    )
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, icon: DinaIcon? = null, count: Int? = null) {
    Row(
        modifier.fillMaxWidth().padding(top = Dina.spacing.m, bottom = Dina.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            SketchIcon(icon, null, tint = Dina.colors.accent, size = Dina.sizes.icon)
            Spacer(Modifier.width(Dina.spacing.iconGap))
        }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = Dina.type.heading, color = Dina.colors.ink)
        AnimatedVisibility(count != null && count > 0, enter = Dina.motion.enter(), exit = Dina.motion.exit()) {
            Badge((count ?: 0).toString())
        }
    }
}

@Composable
fun Badge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier.sizeIn(minWidth = Dina.sizes.iconLarge + Dina.spacing.xs)
            .background(Dina.colors.accentSoft, Dina.shapes.pill)
            .padding(horizontal = Dina.spacing.s, vertical = Dina.spacing.xxs),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Dina.type.caption, color = Dina.colors.onAccentSoft) }
}

/** Small rounded label pill, e.g. "Cada día". */
@Composable
fun Chip(text: String, modifier: Modifier = Modifier, icon: DinaIcon? = null, tone: CardTone = CardTone.ACCENT) {
    val c = Dina.colors
    val fill = when (tone) { CardTone.PLAIN -> c.surfaceAlt; CardTone.ACCENT -> c.accentSoft; CardTone.WARM -> c.warmSoft }
    val ink = when (tone) { CardTone.PLAIN -> c.inkMuted; CardTone.ACCENT -> c.onAccentSoft; CardTone.WARM -> c.onWarm }
    Row(
        modifier
            .background(fill, Dina.shapes.pill)
            .padding(horizontal = Dina.spacing.s + Dina.spacing.xxs, vertical = Dina.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            SketchIcon(icon, null, tint = ink, size = Dina.sizes.iconSmall)
            Spacer(Modifier.width(Dina.spacing.xs))
        }
        Text(text, style = Dina.type.caption, color = ink)
    }
}

/** Sleek modern toggle switch with crisp circular thumb. */
@Composable
fun DinaSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val c = Dina.colors
    val motion = Dina.motion
    val position by animateFloatAsState(if (checked) 1f else 0f, motion.spring(motion.snappy), label = "switch")
    val track by animateColorAsState(if (checked) c.accent else c.surfaceSunken, motion.tween(motion.standard), label = "switchTrack")
    val outline by animateColorAsState(if (checked) c.accent else c.lineStrong, motion.tween(motion.standard), label = "switchLine")
    val thumb = if (checked) c.onAccent else if (c.isDark) c.inkMuted else Color.White
    val interactive = if (onCheckedChange == null) Modifier else
        Modifier.minimumInteractiveComponentSize().toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
    Spacer(
        modifier.then(interactive).size(Dina.sizes.switchWidth, Dina.sizes.switchHeight).drawWithCache {
            val h = size.height
            val corner = CornerRadius(h / 2f)
            val border = Stroke(width = 1.2.dp.toPx())
            val travel = size.width - h
            onDrawBehind {
                drawRoundRect(track, cornerRadius = corner)
                if (!checked) drawRoundRect(outline, cornerRadius = corner, style = border)
                val p = position.coerceIn(0f, 1f)
                val cx = h / 2f + travel * p
                val r = h * (0.34f + 0.05f * p)
                drawCircle(thumb, radius = r, center = Offset(cx, h / 2f))
            }
        },
    )
}

/** Smooth capsule slider with clean circular ring thumb; Material handles touch and accessibility. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DinaSlider(value: Float, onValueChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, modifier: Modifier = Modifier, steps: Int = 0, onValueChangeFinished: (() -> Unit)? = null) {
    val c = Dina.colors
    val motion = Dina.motion
    val interaction = remember { MutableInteractionSource() }
    val dragging by interaction.collectIsPressedAsState()
    val grab by animateFloatAsState(if (dragging) 1f else 0f, motion.spring(motion.snappy), label = "grab")
    val fraction by rememberUpdatedState(((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f))
    val thumbCenterColor = if (c.isDark) c.surface else Color.White
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        valueRange = range,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        interactionSource = interaction,
        thumb = {
            Spacer(
                Modifier.size(Dina.sizes.sliderThumb).drawWithCache {
                    val baseR = size.minDimension / 2f - 2.dp.toPx()
                    val ringStroke = Stroke(width = 2.5.dp.toPx())
                    onDrawBehind {
                        val r = baseR * (1f + 0.10f * grab)
                        val center = Offset(size.width / 2f, size.height / 2f)
                        if (grab > 0.05f) drawCircle(c.accent.copy(alpha = 0.18f * grab), radius = size.minDimension / 2f, center = center)
                        drawCircle(thumbCenterColor, radius = r, center = center)
                        drawCircle(c.accent, radius = r, center = center, style = ringStroke)
                    }
                },
            )
        },
        track = {
            Spacer(
                Modifier.fillMaxWidth().height(Dina.sizes.bar).drawWithCache {
                    val corner = CornerRadius(size.height / 2f)
                    val tick = size.height * 0.18f
                    onDrawBehind {
                        drawRoundRect(c.surfaceSunken, cornerRadius = corner)
                        clipRect(right = size.width * fraction) {
                            drawRoundRect(c.accent, cornerRadius = corner)
                        }
                        for (i in 1..steps) {
                            val x = size.width * i / (steps + 1)
                            drawCircle(if (x <= size.width * fraction) c.onAccent else c.inkMuted, tick, Offset(x, size.height / 2f), alpha = 0.65f)
                        }
                    }
                },
            )
        },
    )
}

/** Title + description + switch inside a grouped or standalone container. */
@Composable
fun ToggleRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    DinaCard(padding = PaddingValues(0.dp)) {
        GroupedToggleRow(title, detail, checked, onChange)
    }
}

/** Flat toggle row intended for use inside [GroupedCard]. */
@Composable
fun GroupedToggleRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .pressFeedback(interaction)
            .toggleable(value = checked, interactionSource = interaction, indication = null, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = Dina.spacing.cardX, vertical = Dina.spacing.m + Dina.spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Dina.type.bodyStrong, color = Dina.colors.ink)
            if (detail.isNotBlank()) Caption(detail, Modifier.padding(top = Dina.spacing.xxs))
        }
        Spacer(Modifier.width(Dina.spacing.m))
        DinaSwitch(checked, onCheckedChange = null)
    }
}

/** Clickable navigation/action row inside [GroupedCard]. */
@Composable
fun GroupedActionRow(
    title: String,
    detail: String? = null,
    icon: DinaIcon? = null,
    trailingIcon: DinaIcon? = DinaIcon.CHEVRON_RIGHT,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val c = Dina.colors
    val interaction = remember { MutableInteractionSource() }
    val tint = if (destructive) c.danger else c.ink
    Row(
        Modifier
            .fillMaxWidth()
            .pressFeedback(interaction)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .heightIn(min = Dina.spacing.touch)
            .padding(horizontal = Dina.spacing.cardX, vertical = Dina.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            SketchIcon(icon, null, tint = if (destructive) c.danger else c.accent, size = Dina.sizes.icon)
            Spacer(Modifier.width(Dina.spacing.m))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Dina.type.bodyStrong, color = tint)
            if (detail != null) Caption(detail, Modifier.padding(top = Dina.spacing.xxs))
        }
        if (trailingIcon != null) {
            SketchIcon(trailingIcon, null, tint = if (destructive) c.danger.copy(alpha = 0.7f) else c.inkMuted, size = Dina.sizes.iconSmall)
        }
    }
}

@Composable
fun InfoRow(title: String, detail: String? = null) {
    DinaCard(padding = PaddingValues(horizontal = Dina.spacing.cardX, vertical = Dina.spacing.m + Dina.spacing.xxs)) {
        Text(title, style = Dina.type.bodyStrong, color = Dina.colors.ink)
        detail?.let { Caption(it, Modifier.padding(top = Dina.spacing.xxs)) }
    }
}

/** Several facts in one card, title over detail, separated by hairline dividers. */
@Composable
fun InfoGroup(rows: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    GroupedCard(modifier) {
        rows.forEachIndexed { index, (title, detail) ->
            if (index > 0) SketchDivider(Modifier.padding(horizontal = Dina.spacing.cardX), seed = 95 + index)
            Column(Modifier.fillMaxWidth().padding(horizontal = Dina.spacing.cardX, vertical = Dina.spacing.m).semantics(mergeDescendants = true) {}) {
                Text(title, style = Dina.type.bodyStrong, color = Dina.colors.ink)
                Caption(detail, Modifier.padding(top = Dina.spacing.xxs))
            }
        }
    }
}

/** One line of a [MetricTable]; [strong] lines stand out (totals). */
class Metric(val label: String, val value: String, val strong: Boolean = false, val indent: Boolean = false)

/** Label on the left, tabular value on the right. */
@Composable
fun MetricTable(rows: List<Metric>, modifier: Modifier = Modifier) {
    val c = Dina.colors
    Column(modifier.fillMaxWidth()) {
        rows.forEachIndexed { index, row ->
            if (index > 0) SketchDivider(color = c.line.copy(alpha = 0.7f), seed = 120 + index)
            Row(
                Modifier.fillMaxWidth().padding(vertical = Dina.spacing.s + Dina.spacing.xxs).semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(Dina.spacing.m),
            ) {
                Text(
                    row.label,
                    Modifier.weight(0.46f).padding(start = if (row.indent) Dina.spacing.m else 0.dp),
                    style = if (row.strong) Dina.type.label else Dina.type.caption,
                    color = if (row.strong) c.ink else c.inkMuted,
                )
                Text(
                    row.value,
                    Modifier.weight(0.54f),
                    style = if (row.strong) Dina.type.label else Dina.type.caption,
                    color = if (row.strong) c.accent else c.ink,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/** Quiet, compact empty row with a crisp icon badge instead of repeating full mascot cards. */
@Composable
fun EmptyState(
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    mood: VoiceState = VoiceState.IDLE,
    icon: DinaIcon? = null,
    action: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val c = Dina.colors
    val glyph = icon ?: when (mood) {
        VoiceState.LOADING -> DinaIcon.BELL
        VoiceState.ACTIVATED -> DinaIcon.STOPWATCH
        VoiceState.FOLLOW_UP -> DinaIcon.HOURGLASS
        else -> DinaIcon.SPARK
    }
    DinaCard(modifier, padding = PaddingValues(horizontal = Dina.spacing.cardX, vertical = Dina.spacing.m + Dina.spacing.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).background(c.accentSoft, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                SketchIcon(glyph, null, tint = c.accent, size = Dina.sizes.icon)
            }
            Column(Modifier.padding(start = Dina.spacing.m).weight(1f)) {
                Text(title, style = Dina.type.bodyStrong, color = c.ink)
                Caption(detail, Modifier.padding(top = Dina.spacing.xxs))
            }
        }
        action?.invoke(this)
    }
}

/** Top-level app tabs for the bottom navigation bar. */
enum class MainTab(val label: String, val icon: DinaIcon) {
    VOICE("Voz", DinaIcon.MIC),
    CHAT("Chat", DinaIcon.CHAT),
    THINGS("Mis cosas", DinaIcon.LIST),
}

/**
 * Clean anchored bottom navigation bar shared by Voz, Chat and Mis cosas.
 * Highlights the active tab with a soft emerald pill and shows a counter/ringing dot on Mis cosas.
 */
@Composable
fun DinaBottomBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    thingsCount: Int,
    hasRinging: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = Dina.colors
    val motion = Dina.motion
    Column(modifier.fillMaxWidth().background(c.surface)) {
        SketchDivider(color = c.line)
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Dina.spacing.m, vertical = Dina.spacing.s)
                .selectableGroup(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MainTab.entries.forEach { tab ->
                val active = tab == selected
                val tint by animateColorAsState(if (active) c.accent else c.inkMuted, motion.tween(motion.quick), label = "navTint")
                val pillFill by animateColorAsState(if (active) c.accentSoft else Color.Transparent, motion.tween(motion.quick), label = "navPill")
                val interaction = remember { MutableInteractionSource() }
                Column(
                    Modifier
                        .weight(1f)
                        .pressFeedback(interaction)
                        .selectable(selected = active, interactionSource = interaction, indication = null, role = Role.Tab) { onSelect(tab) }
                        .padding(vertical = Dina.spacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .width(58.dp)
                            .height(30.dp)
                            .background(pillFill, Dina.shapes.pill),
                        contentAlignment = Alignment.Center,
                    ) {
                        SketchIcon(tab.icon, null, tint = tint, size = Dina.sizes.icon)
                        if (tab == MainTab.THINGS && (thingsCount > 0 || hasRinging)) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-10).dp, y = 3.dp)
                                    .size(if (hasRinging) 9.dp else 7.dp)
                                    .background(if (hasRinging) c.warm else c.accent, CircleShape)
                                    .border(1.5.dp, if (active) pillFill else c.surface, CircleShape),
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    FitText(
                        tab.label,
                        if (active) Dina.type.label.copy(fontSize = 12.sp) else Dina.type.caption.copy(fontSize = 12.sp),
                        { tint },
                    )
                }
            }
        }
    }
}

/** Secondary screen scaffold: crisp back button, large title scrolling cleanly into the sticky top bar. */
@Composable
fun ScreenScaffold(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    content: LazyListScope.() -> Unit,
) {
    val c = Dina.colors
    val motion = Dina.motion
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 12 } }
    val barTitle by animateFloatAsState(if (scrolled) 1f else 0f, motion.spring(motion.smooth), label = "barTitle")
    val rise = Dina.spacing.s
    Column(Modifier.fillMaxSize().background(c.background).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = Dina.spacing.s, end = Dina.spacing.gutter, top = Dina.spacing.xs, bottom = Dina.spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(DinaIcon.BACK, "Volver", onBack, style = ButtonStyle.GHOST)
            Text(
                title,
                Modifier.padding(start = Dina.spacing.xs).weight(1f).graphicsLayer {
                    alpha = barTitle
                    translationY = (1f - barTitle) * rise.toPx()
                },
                style = Dina.type.heading,
                color = c.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (scrolled) SketchDivider(color = c.line)
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(start = Dina.spacing.gutter, end = Dina.spacing.gutter, bottom = Dina.spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Dina.spacing.stack),
        ) {
            item(key = "title") {
                Column(Modifier.padding(bottom = Dina.spacing.xs)) {
                    Text(title, Modifier.semantics { heading() }, style = Dina.type.title, color = c.ink)
                    if (subtitle != null) Caption(subtitle, Modifier.padding(top = Dina.spacing.xs))
                }
            }
            content()
        }
    }
}

@Composable
fun ConfirmDialog(title: String, message: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val c = Dina.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = Dina.type.heading, color = c.ink) },
        text = { Text(message, style = Dina.type.body, color = c.inkMuted) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirmLabel, style = Dina.type.label, color = c.danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", style = Dina.type.label, color = c.accent) } },
        containerColor = c.surface,
        shape = Dina.shapes.card,
    )
}
