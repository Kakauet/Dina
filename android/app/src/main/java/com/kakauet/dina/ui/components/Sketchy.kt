package com.kakauet.dina.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kakauet.dina.ui.theme.Dina

/** Corner style for speech bubbles (asymmetric corner instead of pointed triangular tails). */
enum class Tail { NONE, TOP_START, BOTTOM_START, BOTTOM_END }

internal fun bubbleRoundRect(w: Float, h: Float, r: Float, smallR: Float, tail: Tail): RoundRect {
    val maxR = minOf(w, h) / 2f
    val cr = CornerRadius(r.coerceAtMost(maxR))
    val tip = CornerRadius(smallR.coerceAtMost(maxR))
    val rect = Rect(0f, 0f, w, h)
    return when (tail) {
        Tail.NONE -> RoundRect(rect, cr, cr, cr, cr)
        Tail.TOP_START -> RoundRect(rect, topLeft = tip, topRight = cr, bottomRight = cr, bottomLeft = cr)
        Tail.BOTTOM_START -> RoundRect(rect, topLeft = cr, topRight = cr, bottomRight = cr, bottomLeft = tip)
        Tail.BOTTOM_END -> RoundRect(rect, topLeft = cr, topRight = cr, bottomRight = tip, bottomLeft = cr)
    }
}

/**
 * Clean vector card/control background with hairline border and optional subtle drop shadow.
 * Keeps the shared signature across screens while replacing wobbly comic strokes with crisp shapes.
 */
@Composable
fun Modifier.sketchBackground(
    fill: Color,
    outline: Color? = null,
    shadow: Color? = null,
    radius: Dp = Dina.shapes.cardRadius,
    tail: Tail = Tail.NONE,
    stroke: Dp = Dina.sizes.stroke,
    shadowOffset: Dp = Dina.sizes.shadowOffset,
    seed: Int = 1,
): Modifier = this.then(
    remember(fill, outline, shadow, radius, tail, stroke, shadowOffset, seed) {
        Modifier.drawWithCache {
            val r = radius.toPx()
            val smallR = minOf(r, 6.dp.toPx())
            val strokePx = stroke.toPx()
            val rr = bubbleRoundRect(size.width, size.height, r, smallR, tail)
            val fillPath = Path().apply { addRoundRect(rr) }
            val borderStroke = if (outline != null && strokePx > 0f) Stroke(width = strokePx) else null
            onDrawBehind {
                drawPath(fillPath, fill)
                if (outline != null && borderStroke != null) {
                    drawPath(fillPath, outline, style = borderStroke)
                }
            }
        }
    },
)

@Composable
fun Halo(color: Color, shadow: Color, outline: Color?, modifier: Modifier = Modifier) = Halo({ color }, shadow, outline, modifier)

/**
 * Ambient luminous aura behind Dina instead of a flat sticker circle.
 * [color] and [outline] are read in the draw phase so idle/listening/speaking transitions animate smoothly.
 */
@Composable
fun Halo(color: () -> Color, shadow: Color, outline: Color?, modifier: Modifier = Modifier) {
    val fill by rememberUpdatedState(color)
    val tintOutline by rememberUpdatedState(outline)
    Spacer(
        modifier.drawWithCache {
            val strokePx = 1.5.dp.toPx()
            onDrawBehind {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f
                val base = fill()
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to base.copy(alpha = 0.72f),
                        0.52f to base.copy(alpha = 0.42f),
                        0.80f to base.copy(alpha = 0.14f),
                        1.0f to Color.Transparent,
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
                val ring = tintOutline
                if (ring != null && ring.alpha > 0.01f) {
                    drawCircle(
                        color = ring,
                        radius = radius * 0.86f,
                        center = center,
                        style = Stroke(width = strokePx),
                    )
                }
            }
        },
    )
}

/**
 * Crisp circular progress dial: subtle track and rounded-cap arc swept clockwise from 12 o'clock.
 */
@Composable
fun SketchRing(
    progress: () -> Float,
    color: Color,
    track: Color,
    modifier: Modifier = Modifier,
    thickness: Dp = Dina.sizes.dialStroke,
) {
    val pState by rememberUpdatedState(progress)
    Spacer(
        modifier.drawWithCache {
            val width = thickness.toPx()
            val inset = width / 2f + 1.dp.toPx()
            val arcSize = Size((size.width - inset * 2f).coerceAtLeast(1f), (size.height - inset * 2f).coerceAtLeast(1f))
            val topLeft = Offset(inset, inset)
            val trackStroke = Stroke(width = width)
            val activeStroke = Stroke(width = width, cap = StrokeCap.Round)
            onDrawBehind {
                drawArc(
                    color = track,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = trackStroke,
                )
                val p = pState().coerceIn(0f, 1f)
                if (p > 0.004f) {
                    drawArc(
                        color = color,
                        startAngle = -90f,
                        sweepAngle = if (p >= 0.998f) 360f else 360f * p,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = if (p >= 0.998f) trackStroke else activeStroke,
                    )
                }
            }
        },
    )
}

/** Crisp rounded checkbox whose checkmark animates smoothly in place. */
@Composable
fun SketchCheck(checked: Boolean, color: Color, outline: Color, mark: Color, modifier: Modifier = Modifier, size: Dp = Dina.sizes.iconLarge) {
    val motion = Dina.motion
    val progress by animateFloatAsState(if (checked) 1f else 0f, motion.spring(motion.smooth), label = "check")
    Spacer(
        modifier.size(size).drawWithCache {
            val s = this.size.minDimension
            val radius = CornerRadius(s * 0.28f)
            val strokePx = 1.6.dp.toPx()
            val markStroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val tickPath = Path()
            onDrawBehind {
                val p = progress.coerceIn(0f, 1f)
                val boxInset = strokePx / 2f
                val boxSize = Size(s - strokePx, s - strokePx)
                if (p > 0.01f) {
                    drawRoundRect(color = color, topLeft = Offset.Zero, size = Size(s, s), cornerRadius = radius, alpha = p)
                }
                if (p < 0.99f) {
                    drawRoundRect(
                        color = outline,
                        topLeft = Offset(boxInset, boxInset),
                        size = boxSize,
                        cornerRadius = radius,
                        alpha = 1f - p * 0.6f,
                        style = Stroke(width = strokePx),
                    )
                }
                if (p > 0.05f) {
                    tickPath.rewind()
                    val reach = p * 2f
                    val x0 = TICK_X[0] * s; val y0 = TICK_Y[0] * s
                    val x1 = TICK_X[1] * s; val y1 = TICK_Y[1] * s
                    val x2 = TICK_X[2] * s; val y2 = TICK_Y[2] * s
                    tickPath.moveTo(x0, y0)
                    val first = reach.coerceAtMost(1f)
                    tickPath.lineTo(x0 + (x1 - x0) * first, y0 + (y1 - y0) * first)
                    if (reach > 1f) {
                        val second = (reach - 1f).coerceAtMost(1f)
                        tickPath.lineTo(x1 + (x2 - x1) * second, y1 + (y2 - y1) * second)
                    }
                    drawPath(tickPath, mark, style = markStroke)
                }
            }
        },
    )
}

private val TICK_X = floatArrayOf(0.26f, 0.44f, 0.76f)
private val TICK_Y = floatArrayOf(0.52f, 0.70f, 0.32f)

/**
 * Clean linear capsule progress bar. [progress] is read in the draw phase; [shimmer] sweeps a soft
 * light sheen over the filled region.
 */
@Composable
fun SketchBar(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = Dina.colors.accent,
    track: Color = Dina.colors.surfaceSunken,
    outline: Color = Dina.colors.lineStrong,
    shimmer: (() -> Float)? = null,
) {
    val highlight = Dina.colors.onAccent.copy(alpha = 0.28f)
    val pState by rememberUpdatedState(progress)
    val sState by rememberUpdatedState(shimmer)
    Spacer(
        modifier.fillMaxWidth().height(Dina.sizes.bar).drawWithCache {
            val r = size.height / 2f
            val capsule = Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(r))) }
            onDrawBehind {
                clipPath(capsule) {
                    drawRect(track)
                    val p = pState().coerceIn(0f, 1f)
                    if (p > 0f) {
                        val fillWidth = size.width * p
                        drawRoundRect(color, topLeft = Offset.Zero, size = Size(fillWidth, size.height), cornerRadius = CornerRadius(r))
                        val phase = sState?.invoke()
                        if (phase != null) {
                            clipRect(right = fillWidth) {
                                val band = size.width * 0.24f
                                drawRect(highlight, Offset(-band + (fillWidth + band) * phase, 0f), Size(band, size.height))
                            }
                        }
                    }
                }
            }
        },
    )
}

/** Five clean pill bars that rise smoothly with [level] (0..1, read in the draw phase). */
@Composable
fun LevelMeter(level: () -> Float, modifier: Modifier = Modifier, color: Color = Dina.colors.accent) {
    val lState by rememberUpdatedState(level)
    Spacer(
        modifier.size(Dina.sizes.meterWidth, Dina.sizes.meterHeight).drawWithCache {
            val bars = METER_REACH.size
            val gap = size.width / (bars * 2.5f)
            val w = (size.width - gap * (bars - 1)) / bars
            val radius = CornerRadius(w / 2f)
            onDrawBehind {
                val l = lState().coerceIn(0f, 1f)
                for (i in 0 until bars) {
                    val h = (w + (size.height - w) * (l * METER_REACH[i]).coerceAtMost(1f))
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(i * (w + gap), (size.height - h) / 2f),
                        size = Size(w, h),
                        cornerRadius = radius,
                        alpha = 0.45f + 0.55f * l,
                    )
                }
            }
        },
    )
}

private val METER_REACH = floatArrayOf(0.55f, 1.0f, 1.45f, 1.0f, 0.55f)

/** Clean 1 dp hairline rule between rows of a grouped card. */
@Composable
fun SketchDivider(modifier: Modifier = Modifier, color: Color = Dina.colors.line, seed: Int = 95) {
    Spacer(
        modifier.fillMaxWidth().height(1.dp).drawWithCache {
            onDrawBehind {
                drawRect(color)
            }
        },
    )
}
