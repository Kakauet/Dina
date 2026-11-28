package com.kakauet.dina.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.kakauet.dina.ui.theme.Dina
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Clean vector pen on a 24 × 24 grid with uniform rounded stroke geometry. */
internal class IconPen(internal val strokePath: Path, private val fillPath: Path, internal val unit: Float) {

    fun line(x0: Float, y0: Float, x1: Float, y1: Float) {
        strokePath.moveTo(x0 * unit, y0 * unit)
        strokePath.lineTo(x1 * unit, y1 * unit)
    }

    fun polyline(vararg xy: Float) {
        if (xy.size < 4) return
        strokePath.moveTo(xy[0] * unit, xy[1] * unit)
        for (i in 2 until xy.size step 2) strokePath.lineTo(xy[i] * unit, xy[i + 1] * unit)
    }

    fun polygon(vararg xy: Float) {
        if (xy.size < 6) return
        strokePath.moveTo(xy[0] * unit, xy[1] * unit)
        for (i in 2 until xy.size step 2) strokePath.lineTo(xy[i] * unit, xy[i + 1] * unit)
        strokePath.close()
    }

    fun fillPolygon(vararg xy: Float) {
        if (xy.size < 6) return
        fillPath.moveTo(xy[0] * unit, xy[1] * unit)
        for (i in 2 until xy.size step 2) fillPath.lineTo(xy[i] * unit, xy[i + 1] * unit)
        fillPath.close()
    }

    fun roundRect(left: Float, top: Float, right: Float, bottom: Float, r: Float) {
        strokePath.addRoundRect(
            RoundRect(left * unit, top * unit, right * unit, bottom * unit, CornerRadius(r * unit)),
        )
    }

    fun circle(cx: Float, cy: Float, r: Float, fill: Boolean = false) {
        val target = if (fill) fillPath else strokePath
        target.addOval(Rect((cx - r) * unit, (cy - r) * unit, (cx + r) * unit, (cy + r) * unit))
    }

    fun arc(cx: Float, cy: Float, r: Float, startDeg: Float, sweepDeg: Float) {
        strokePath.addArc(Rect((cx - r) * unit, (cy - r) * unit, (cx + r) * unit, (cy + r) * unit), startDeg, sweepDeg)
    }

    fun cubic(x0: Float, y0: Float, cx1: Float, cy1: Float, cx2: Float, cy2: Float, x1: Float, y1: Float) {
        strokePath.moveTo(x0 * unit, y0 * unit)
        strokePath.cubicTo(cx1 * unit, cy1 * unit, cx2 * unit, cy2 * unit, x1 * unit, y1 * unit)
    }
}

/** Crisp geometric rounded-stroke icon set. */
enum class DinaIcon(internal val draw: IconPen.() -> Unit) {
    MIC({
        roundRect(9f, 2.8f, 15f, 13.4f, 3f)
        arc(12f, 10.6f, 6.1f, 0f, 180f)
        line(12f, 16.7f, 12f, 20.6f)
        line(8.8f, 20.6f, 15.2f, 20.6f)
    }),
    CHAT({
        strokePath.apply {
            val u = unit
            moveTo(20.5f * u, 11.4f * u)
            cubicTo(20.5f * u, 15.7f * u, 16.7f * u, 18.8f * u, 12f * u, 18.8f * u)
            cubicTo(10.5f * u, 18.8f * u, 9.1f * u, 18.5f * u, 7.9f * u, 17.9f * u)
            lineTo(3.8f * u, 19.6f * u)
            lineTo(5.1f * u, 15.6f * u)
            cubicTo(4.1f * u, 14.3f * u, 3.5f * u, 12.9f * u, 3.5f * u, 11.4f * u)
            cubicTo(3.5f * u, 7.1f * u, 7.3f * u, 4f * u, 12f * u, 4f * u)
            cubicTo(16.7f * u, 4f * u, 20.5f * u, 7.1f * u, 20.5f * u, 11.4f * u)
            close()
        }
        line(8.6f, 10.2f, 15.4f, 10.2f)
        line(8.6f, 13.2f, 13.2f, 13.2f)
    }),
    GEAR({
        val teeth = 8
        val outerR = 9.4f
        val innerR = 7.4f
        val xy = FloatArray(teeth * 4 * 2)
        for (i in 0 until teeth) {
            val baseDeg = i * (360f / teeth)
            val pts = floatArrayOf(
                baseDeg - 17f, innerR,
                baseDeg - 9f, outerR,
                baseDeg + 9f, outerR,
                baseDeg + 17f, innerR,
            )
            for (p in 0..3) {
                val a = pts[p * 2] * PI.toFloat() / 180f
                xy[(i * 4 + p) * 2] = 12f + cos(a) * pts[p * 2 + 1]
                xy[(i * 4 + p) * 2 + 1] = 12f + sin(a) * pts[p * 2 + 1]
            }
        }
        polygon(*xy)
        circle(12f, 12f, 3.1f)
    }),
    LIST({
        polyline(3.8f, 6.6f, 5.4f, 8.2f, 8.5f, 4.9f)
        line(11.4f, 6.6f, 20.2f, 6.6f)
        polyline(3.8f, 12.2f, 5.4f, 13.8f, 8.5f, 10.5f)
        line(11.4f, 12.2f, 20.2f, 12.2f)
        circle(5.9f, 18f, 1.3f, fill = true)
        line(11.4f, 18f, 20.2f, 18f)
    }),
    SEND({
        line(12f, 19.2f, 12f, 5f)
        polyline(6.2f, 10.8f, 12f, 4.8f, 17.8f, 10.8f)
    }),
    PLUS({
        line(12f, 5.2f, 12f, 18.8f)
        line(5.2f, 12f, 18.8f, 12f)
    }),
    CLOSE({
        line(6.4f, 6.4f, 17.6f, 17.6f)
        line(17.6f, 6.4f, 6.4f, 17.6f)
    }),
    CHECK({
        polyline(5f, 12.4f, 9.8f, 17.2f, 19f, 7.2f)
    }),
    TRASH({
        line(4.5f, 7f, 19.5f, 7f)
        polyline(9f, 7f, 9.8f, 4.2f, 14.2f, 4.2f, 15f, 7f)
        polyline(6.4f, 7f, 7.4f, 19.6f, 16.6f, 19.6f, 17.6f, 7f)
        line(10.3f, 10.8f, 10.3f, 16f)
        line(13.7f, 10.8f, 13.7f, 16f)
    }),
    PLAY({
        fillPolygon(7.5f, 5.2f, 18.8f, 12f, 7.5f, 18.8f)
    }),
    PAUSE({
        line(8.8f, 5.8f, 8.8f, 18.2f)
        line(15.2f, 5.8f, 15.2f, 18.2f)
    }),
    REFRESH({
        arc(12f, 12f, 7.2f, 30f, 285f)
        polyline(17.1f, 3.6f, 17.1f, 6.9f, 13.8f, 6.9f)
    }),
    BELL({
        strokePath.apply {
            val u = unit
            moveTo(18f * u, 15.6f * u)
            lineTo(18f * u, 10.2f * u)
            cubicTo(18f * u, 6.8f * u, 15.4f * u, 4.4f * u, 12f * u, 4.4f * u)
            cubicTo(8.6f * u, 4.4f * u, 6f * u, 6.8f * u, 6f * u, 10.2f * u)
            lineTo(6f * u, 15.6f * u)
            lineTo(4.2f * u, 17.4f * u)
            lineTo(19.8f * u, 17.4f * u)
            close()
        }
        line(12f, 2.8f, 12f, 4.3f)
        arc(12f, 18.4f, 2.2f, 10f, 160f)
    }),
    HOURGLASS({
        line(6.5f, 3.6f, 17.5f, 3.6f)
        line(6.5f, 20.4f, 17.5f, 20.4f)
        cubic(8f, 3.8f, 8f, 8.8f, 12f, 11.6f, 12f, 12f)
        cubic(12f, 12f, 12f, 12.4f, 16f, 15.2f, 16f, 20.2f)
        cubic(16f, 3.8f, 16f, 8.8f, 12f, 11.6f, 12f, 12f)
        cubic(12f, 12f, 12f, 12.4f, 8f, 15.2f, 8f, 20.2f)
    }),
    STOPWATCH({
        circle(12f, 13.4f, 7.2f)
        line(9.6f, 3.2f, 14.4f, 3.2f)
        line(12f, 3.4f, 12f, 6.2f)
        line(12f, 13.4f, 14.8f, 10.6f)
    }),
    CART({
        polyline(3f, 5f, 5.8f, 5f, 8.1f, 14.8f, 17.8f, 14.8f, 20.2f, 8f, 6.8f, 8f)
        circle(9.2f, 18.8f, 1.4f, fill = true)
        circle(16.8f, 18.8f, 1.4f, fill = true)
    }),
    BACK({
        line(19f, 12f, 5.4f, 12f)
        polyline(11.2f, 6.2f, 5.4f, 12f, 11.2f, 17.8f)
    }),
    SNOOZE({
        polyline(4.5f, 7.2f, 10.5f, 7.2f, 4.5f, 13.2f, 10.5f, 13.2f)
        polyline(13.8f, 12.2f, 19.2f, 12.2f, 13.8f, 17.6f, 19.2f, 17.6f)
    }),
    CLOCK({
        circle(12f, 12f, 8.4f)
        polyline(12f, 7.2f, 12f, 12f, 15.6f, 14f)
    }),
    SPEAKER({
        polygon(4.2f, 9.6f, 8.2f, 9.6f, 13f, 5.2f, 13f, 18.8f, 8.2f, 14.4f, 4.2f, 14.4f)
        arc(13.2f, 12f, 4.2f, -45f, 90f)
        arc(13.2f, 12f, 7.6f, -48f, 96f)
    }),
    SPARK({
        fillPolygon(12f, 3.4f, 14f, 10f, 20.6f, 12f, 14f, 14f, 12f, 20.6f, 10f, 14f, 3.4f, 12f, 10f, 10f)
    }),
    CHEVRON_RIGHT({
        polyline(9.2f, 6.2f, 15f, 12f, 9.2f, 17.8f)
    }),
}

/** Clean vector icon; decorative unless [contentDescription] is supplied. */
@Composable
fun SketchIcon(
    icon: DinaIcon,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = Dina.sizes.iconLarge,
) {
    val described = if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier
    Spacer(
        modifier.size(size).then(described).drawWithCache {
            val strokePath = Path()
            val fillPath = Path()
            val unit = this.size.minDimension / 24f
            val strokeWidth = maxOf(unit * 1.9f, 1.6f * density)
            IconPen(strokePath, fillPath, unit).apply(icon.draw)
            val strokeStyle = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind {
                if (!fillPath.isEmpty) drawPath(fillPath, tint)
                if (!strokePath.isEmpty) drawPath(strokePath, tint, style = strokeStyle)
            }
        },
    )
}
