package com.kakauet.dina.ui.character

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val DEG = (PI / 180.0).toFloat()

/**
 * One character design. Coordinates are fractions of the square canvas (ground at [GROUND]).
 * [prepare] builds the paths that never change for a canvas size, one set per boil drawing;
 * [body] draws everything behind the face for the current pose.
 */
internal abstract class Rig {
    abstract val faceX: Float
    abstract val faceY: Float
    open val faceScale = 1f
    /** Where thought dots, sparkles and z's grow from. */
    abstract val crownX: Float
    abstract val crownY: Float
    abstract val sweatX: Float
    abstract val sweatY: Float
    /** Sound ripples travel between these distances from the face. */
    open val auraMin = 0.31f
    open val auraMax = 0.45f
    /** Whether she can wave hello; [handX], [handY] is where the waving hand (or leaf) is. */
    open val waves = false
    open val handX = 0f
    open val handY = 0f

    abstract fun prepare(f: Frame)
    abstract fun DrawScope.body(f: Frame, pose: Pose)

    private var built = -1

    protected fun update(f: Frame) {
        if (built == f.version) return
        built = f.version
        shade(f)
    }

    protected abstract fun shade(f: Frame)
}

private fun boilPaths() = Array(BOIL_FRAMES) { Path() }

private fun swing(pose: Pose) = 20f * sin(pose.overlayTime * 13f)
private fun droop(pose: Pose) = (pose.flop * 650f).coerceIn(-35f, 35f)
private fun trail(pose: Pose) = pose.sway.coerceIn(-30f, 30f)

private inline fun DrawScope.rotated(x: Float, y: Float, degrees: Float, block: DrawScope.() -> Unit) =
    withTransform({ translate(x, y); rotate(degrees, Offset.Zero) }, block)

private fun lightAcross(degrees: Float): Float {
    val a = degrees * DEG
    return 0.45f * sin(a) - 0.9f * cos(a)
}

private inline fun DrawScope.behind(body: Path, cut: Boolean, block: DrawScope.() -> Unit) {
    if (cut) clipPath(body, ClipOp.Difference, block) else block()
}

private fun DrawScope.stem(f: Frame, width: Float, core: Color, seed: Int) {
    val sk = f.sk
    val ink = f.path()
    sk.brush(ink, width, f.seed(seed), variation = 0.12f, taper = 0.25f, weight = 0f)
    drawPath(ink, f.colors.ink)
    if (f.detail) {
        val green = f.path()
        sk.brush(green, width * 0.44f, f.seed(seed + 1), variation = 0.1f, taper = 0.4f, weight = 0f)
        drawPath(green, core)
    }
}

/**
 * Clean botanical leaf: base at the origin pointing along +x. One continuous outline hugs the fill
 * with zero corner gaps and a single soft midrib instead of dense noisy side veins.
 */
private fun leafShape(f: Frame, length: Float, width: Float, seed: Int, fill: Path, ink: Path, veins: Path) {
    val sk = f.sk
    fill.rewind(); ink.rewind(); veins.rewind()
    val l = length
    val w = width
    val ux = 0.44f * l
    val uy = -0.82f * w
    val dx = 0.52f * l
    val dy = 0.78f * w
    sk.begin()
        .quad(0f, 0f, ux, uy, l, 0f, 12)
        .quad(l, 0f, dx, dy, 0f, 0f, 12)
        .polyline(closed = true)
    sk.fill(fill)
    sk.brush(ink, f.ink * 0.9f * (l / f.u(0.2f)).coerceIn(0.65f, 1f), f.seed(seed + 20), variation = 0.14f, weight = 0.2f)
    if (f.detail) {
        sk.begin().point(0.08f * l, 0f).point(0.46f * l, -0.04f * w).point(0.84f * l, -0.01f * w).curve(false, 5)
        sk.brush(veins, f.ink * 0.42f, f.seed(seed + 40), variation = 0.1f, taper = 0.9f, weight = 0f)
    }
}

private fun leafLight(f: Frame, length: Float) = Brush.horizontalGradient(
    0f to mix(f.colors.leaf, f.colors.leafShade, 0.16f),
    0.45f to f.colors.leaf,
    1f to mix(f.colors.leaf, f.colors.leafLight, 0.72f),
    startX = 0f,
    endX = length,
)

/** Brote: clean rounded seed with a sculpted two-leaf sprout. */
internal class BroteRig : Rig() {
    override val faceX = 0.5f
    override val faceY = 0.655f
    override val faceScale = 0.95f
    override val crownX = 0.6f
    override val crownY = 0.3f
    override val sweatX = 0.75f
    override val sweatY = 0.5f
    override val auraMin = 0.33f
    override val auraMax = 0.46f
    override val waves = true
    override val handX = 0.68f
    override val handY = 0.2f

    private val beanFill = boilPaths()
    private val beanInk = boilPaths()
    private val beanLight = boilPaths()
    private val socket = boilPaths()
    private val leafFill = Array(2) { boilPaths() }
    private val leafInk = Array(2) { boilPaths() }
    private val leafVeins = Array(2) { boilPaths() }

    private var beanCore = Color.Transparent
    private var beanLit: Brush = SolidColor(Color.Transparent)
    private var leafCore = Color.Transparent
    private var stemCore = Color.Transparent
    private val leafLit = arrayOf<Brush>(SolidColor(Color.Transparent), SolidColor(Color.Transparent))

    override fun prepare(f: Frame) {
        val sk = f.sk
        for (b in 0 until BOIL_FRAMES) {
            f.boil = b
            beanFill[b].rewind(); beanInk[b].rewind(); beanLight[b].rewind(); socket[b].rewind()
            // Build ONE curve per frame so the ink outline always hugs the filled silhouette seamlessly.
            bean(f).jitter(f.jitter * 0.6f, f.seed(7)).curve(true, 10)
            sk.fill(beanFill[b])
            sk.brush(beanInk[b], f.ink, f.seed(6), variation = 0.16f, weight = 0.28f)

            sk.ellipse(f.u(0.355f), f.u(0.502f), f.u(0.039f), f.u(0.022f), 12, phase = -0.85f).curve(true, 5)
            sk.fill(beanLight[b])
            sk.ellipse(f.u(0.402f), f.u(0.470f), f.u(0.010f), f.u(0.0075f), 10).curve(true, 4)
            sk.fill(beanLight[b])
            sk.ellipse(f.u(0.502f), f.u(0.404f), f.u(0.034f), f.u(0.011f), 10).curve(true, 4)
            sk.fill(socket[b])
            for (i in 0..1) leafShape(f, f.u(LEAVES[i * 2]), f.u(LEAVES[i * 2 + 1]), 3 + i, leafFill[i][b], leafInk[i][b], leafVeins[i][b])
        }
    }

    override fun shade(f: Frame) {
        val c = f.colors
        beanCore = mix(c.body, c.bodyShade, 0.24f)
        beanLit = Brush.radialGradient(
            0f to mix(c.body, c.bodyLight, 0.58f),
            0.48f to mix(c.body, c.bodyLight, 0.22f),
            1f to c.body,
            center = Offset(f.u(0.37f + FORM_X), f.u(0.5f + FORM_Y)),
            radius = f.u(0.28f),
        )
        leafCore = mix(c.leaf, c.leafShade, 0.28f)
        stemCore = mix(c.leaf, c.leafShade, 0.32f)
        for (i in 0..1) leafLit[i] = leafLight(f, f.u(LEAVES[i * 2]))
    }

    private fun bean(f: Frame): Sketcher {
        f.sk.begin()
        for (i in BEAN.indices step 2) f.sk.point(f.u(BEAN[i]), f.u(BEAN[i + 1]))
        return f.sk
    }

    override fun DrawScope.body(f: Frame, pose: Pose) {
        update(f)
        val c = f.colors
        val b = f.boil
        val droop = droop(pose)
        val trail = trail(pose)
        val ax = f.u(0.514f + 0.01f * pose.wiggle) - f.u(0.055f) * sin(trail * DEG)
        val ay = f.u(0.292f - 0.012f * pose.perk + 0.25f * pose.flop.coerceIn(-0.04f, 0.04f))
        f.sk.begin().point(f.u(0.5f), f.u(0.41f)).point(f.u(0.503f), f.u(0.35f)).point(ax, ay).curve(false, 6)
        stem(f, f.ink * 1.45f, stemCore, 2)
        for (i in 0..1) {
            var angle = if (i == 0) {
                (-150f + 30f * pose.perk + 12f * pose.wiggle + 30f * pose.cheer + 9f * pose.beat).coerceAtMost(-120f) - droop
            } else {
                (-30f - 30f * pose.perk - 12f * pose.wiggle - 30f * pose.cheer - 9f * pose.beat).coerceAtLeast(-60f) + droop
            }
            angle -= trail
            if (i == 1) {
                angle += (-64f + swing(pose) - angle) * pose.wave.coerceIn(0f, 1f)
                angle += (-58f + 8f * sin(pose.overlayTime * 9f) - angle) * pose.scratch.coerceIn(0f, 1f)
            }
            val w = f.u(LEAVES[i * 2 + 1])
            rotated(ax, ay, angle) {
                riso(
                    f, leafFill[i][b], c.leaf, c.leafShade,
                    formX = 0f, formY = w * 0.4f * lightAcross(angle), core = leafCore, lit = leafLit[i],
                )
                if (f.detail) drawPath(leafVeins[i][b], c.leafShade, alpha = 0.55f)
                drawPath(leafInk[i][b], c.ink)
            }
        }
        riso(
            f, beanFill[b], c.body, c.bodyShade,
            formX = f.u(FORM_X), formY = f.u(FORM_Y), core = beanCore, lit = beanLit,
        )
        drawPath(socket[b], c.bodyShade, alpha = 0.24f)
        drawPath(beanLight[b], c.bodyLight, alpha = 0.85f)
        drawPath(beanInk[b], c.ink)
    }

    private companion object {
        val BEAN = floatArrayOf(
            0.5f, 0.385f, 0.6f, 0.4f, 0.69f, 0.46f, 0.755f, 0.57f, 0.77f, 0.7f, 0.715f, 0.818f, 0.6f, 0.868f,
            0.5f, 0.876f, 0.4f, 0.868f, 0.285f, 0.818f, 0.23f, 0.7f, 0.245f, 0.57f, 0.31f, 0.46f, 0.4f, 0.4f,
        )
        val LEAVES = floatArrayOf(0.228f, 0.118f, 0.180f, 0.095f)
        const val FORM_X = -0.028f
        const val FORM_Y = -0.024f
    }
}

/** Musgo: plush cloud-like moss spirit with soft sculpted lobes, clean belly, and curly sprout. */
internal class MusgoRig : Rig() {
    override val faceX = 0.5f
    override val faceY = 0.555f
    override val crownX = 0.58f
    override val crownY = 0.26f
    override val sweatX = 0.76f
    override val sweatY = 0.43f
    override val auraMin = 0.34f
    override val auraMax = 0.47f
    override val waves = true
    override val handX = 0.82f
    override val handY = 0.45f

    private val footFill = Array(2) { boilPaths() }
    private val footInk = Array(2) { boilPaths() }
    private val armFill = Array(2) { boilPaths() }
    private val armInk = Array(2) { boilPaths() }
    private val belly = boilPaths()
    private val light = boilPaths()
    private val sproutLeafFill = boilPaths()
    private val sproutLeafInk = boilPaths()
    private val sproutLeafVeins = boilPaths()

    private var bodyCore = Color.Transparent
    private var bodyLit: Brush = SolidColor(Color.Transparent)
    private var limbCore = Color.Transparent
    private var footColor = Color.Transparent
    private var stemCore = Color.Transparent
    private var sproutLit: Brush = SolidColor(Color.Transparent)

    override fun prepare(f: Frame) {
        val sk = f.sk
        for (b in 0 until BOIL_FRAMES) {
            f.boil = b
            for (i in 0..1) {
                val s = SIDES[i]
                footFill[i][b].rewind(); footInk[i][b].rewind(); armFill[i][b].rewind(); armInk[i][b].rewind()
                sk.ellipse(0f, 0f, f.u(0.062f), f.u(0.034f), 12, phase = s * 0.25f).curve(true, 5)
                sk.fill(footFill[i][b])
                sk.brush(footInk[i][b], f.ink * 0.88f, f.seed(12 + s), variation = 0.14f, weight = 0.2f)
                arm(f).curve(true, 4)
                sk.fill(armFill[i][b])
                sk.brush(armInk[i][b], f.ink * 0.84f, f.seed(16 + s), variation = 0.14f, weight = 0.2f)
            }
            belly[b].rewind(); light[b].rewind()
            sk.ellipse(f.u(0.5f), f.u(0.702f), f.u(0.152f), f.u(0.098f), 14).curve(true, 5)
            sk.fill(belly[b])
            sk.ellipse(f.u(0.355f), f.u(0.445f), f.u(0.036f), f.u(0.020f), 12, phase = -0.8f).curve(true, 5)
            sk.fill(light[b])
            sk.ellipse(f.u(0.402f), f.u(0.412f), f.u(0.010f), f.u(0.007f), 10).curve(true, 4)
            sk.fill(light[b])
            leafShape(f, f.u(0.086f), f.u(0.050f), 26, sproutLeafFill[b], sproutLeafInk[b], sproutLeafVeins[b])
        }
    }

    override fun shade(f: Frame) {
        val c = f.colors
        bodyCore = mix(c.leaf, c.leafShade, 0.25f)
        bodyLit = Brush.radialGradient(
            0f to mix(c.leaf, c.bodyLight, 0.48f),
            0.45f to mix(c.leaf, c.bodyLight, 0.16f),
            1f to c.leaf,
            center = Offset(f.u(0.38f + FORM_X), f.u(0.45f + FORM_Y)),
            radius = f.u(0.32f),
        )
        limbCore = mix(c.leaf, c.leafShade, 0.26f)
        footColor = mix(c.leaf, c.leafShade, 0.56f)
        stemCore = mix(c.leaf, c.leafShade, 0.32f)
        sproutLit = leafLight(f, f.u(0.086f))
    }

    private fun arm(f: Frame): Sketcher {
        val sk = f.sk
        val l = f.u(ARM)
        val r0 = f.u(0.025f)
        val r1 = f.u(0.033f)
        sk.begin()
        sk.point(0f, -r0).point(l * 0.5f, -(r0 + r1) / 2f * 1.03f)
        for (p in 0..6) {
            val a = -PI.toFloat() / 2f + p * PI.toFloat() / 6f
            sk.point(l + cos(a) * r1, sin(a) * r1)
        }
        sk.point(l * 0.5f, (r0 + r1) / 2f * 1.03f).point(0f, r0)
        for (p in 1..3) {
            val a = PI.toFloat() / 2f + p * PI.toFloat() / 4f
            sk.point(cos(a) * r0, sin(a) * r0)
        }
        return sk
    }

    override fun DrawScope.body(f: Frame, pose: Pose) {
        update(f)
        val c = f.colors
        val sk = f.sk
        val b = f.boil
        val droop = droop(pose)
        val trail = trail(pose)
        val amp = 0.032f + 0.018f * pose.perk.coerceAtLeast(0f)
        // Build the smoothed cloud contour once so fill and ink share the exact perimeter.
        fluff(f, amp, f.seed(20))
        val fill = f.path()
        sk.fill(fill)
        val ink = f.path()
        sk.brush(ink, f.ink, f.seed(24), variation = 0.16f, weight = 0.24f)

        behind(fill, c.leaf.alpha < 0.5f) { limbs(f, pose, droop, trail) }
        riso(
            f, fill, c.leaf, c.leafShade,
            formX = f.u(FORM_X), formY = f.u(FORM_Y), core = bodyCore, lit = bodyLit,
        )
        drawPath(belly[b], c.belly, alpha = 0.94f)
        drawPath(light[b], c.bodyLight, alpha = 0.78f)
        drawPath(ink, c.ink)
    }

    private fun DrawScope.limbs(f: Frame, pose: Pose, droop: Float, trail: Float) {
        val c = f.colors
        val sk = f.sk
        val b = f.boil
        val t = pose.overlayTime
        for (i in 0..1) {
            val s = SIDES[i]
            val lift = (pose.step * s).coerceAtLeast(0f)
            withTransform({
                translate(f.u(0.5f + s * 0.105f), f.u(0.852f - 0.026f * lift))
                rotate(-s * 12f * lift, Offset.Zero)
            }) {
                riso(f, footFill[i][b], footColor, c.ink, textured = false)
                drawPath(footInk[i][b], c.ink)
            }
        }
        for (i in 0..1) {
            val s = SIDES[i]
            val rest = if (s > 0) 26f else 154f
            val bob = s * pose.wiggle * 18f * (0.4f + 0.6f * pose.eyeHappy)
            val beat = -s * 26f * pose.beat
            var angle = rest + bob + beat + s * droop * 0.6f - trail * 0.7f
            val raise: Float
            if (s > 0) {
                val wave = pose.wave.coerceIn(0f, 1f)
                val cheer = pose.cheer.coerceIn(0f, 1f)
                raise = maxOf(wave, cheer)
                val target = if (cheer >= wave) -56f + 5f * sin(t * 7f) else -50f + swing(pose)
                angle += (target - angle) * raise
            } else {
                val scratch = pose.scratch.coerceIn(0f, 1f)
                val cheer = pose.cheer.coerceIn(0f, 1f)
                raise = maxOf(scratch, cheer)
                val target = if (cheer >= scratch) 236f - 5f * sin(t * 7f) else 243f + 9f * sin(t * 9f)
                angle += (target - angle) * raise
            }
            val x = f.u(0.5f + s * (0.222f + 0.005f * raise))
            val y = f.u(0.625f - 0.13f * raise - 0.015f * pose.perk.coerceAtLeast(0f))
            rotated(x, y, angle) {
                riso(
                    f, armFill[i][b], c.leaf, c.leafShade,
                    formX = 0f, formY = f.u(0.012f) * lightAcross(angle), core = limbCore,
                )
                drawPath(armInk[i][b], c.ink)
            }
        }
        val bend = 0.03f * pose.wiggle + 0.035f * (pose.perk - 0.5f).coerceAtMost(0f) - 0.02f * sin(trail * DEG) * 2f
        val tipX = f.u(0.515f + bend)
        val tipY = f.u(0.225f + 0.3f * pose.flop.coerceIn(-0.04f, 0.04f))
        sk.begin().point(f.u(0.5f), f.u(0.34f)).point(f.u(0.492f + bend * 0.3f), f.u(0.27f)).point(tipX, tipY)
            .point(f.u(0.55f + bend), f.u(0.232f)).point(f.u(0.548f + bend), f.u(0.262f)).curve(false, 6)
        stem(f, f.ink * 1.28f, stemCore, 19)
        val leafAngle = -128f + 25f * pose.perk.coerceIn(-1f, 1f) + 14f * pose.wiggle - droop - trail
        rotated(tipX - f.u(0.004f), tipY + f.u(0.004f), leafAngle) {
            riso(
                f, sproutLeafFill[b], c.leaf, c.leafShade, textured = false,
                formX = 0f, formY = f.u(0.02f) * lightAcross(leafAngle), core = limbCore, lit = sproutLit,
            )
            if (f.detail) drawPath(sproutLeafVeins[b], c.leafShade, alpha = 0.5f)
            drawPath(sproutLeafInk[b], c.ink)
        }
    }

    /** Plush rounded moss puffs smoothed through a Catmull-Rom spline instead of flat sawtooth polygons. */
    private fun fluff(f: Frame, amp: Float, seed: Int) {
        val sk = f.sk
        val cx = f.u(0.5f)
        val cy = f.u(0.585f)
        val r = f.u(0.274f)
        val step = 2f * PI.toFloat() / BUMPS
        sk.begin()
        for (j in 0 until BUMPS) {
            val a0 = j * step - PI.toFloat() / 2f + 0.14f
            val lobeSize = r * amp * (1.85f + 0.55f * hash(97, j)) + hash(seed + 1, j) * f.jitter * 0.3f
            val base = r * (0.985f + 0.01f * hash(91, j))
            val aMid = a0 + step * 0.5f
            val aRight = a0 + step * 0.78f
            val aLeft = a0 + step * 0.22f
            sk.point(cx + cos(a0) * base, cy + sin(a0) * base)
            sk.point(cx + cos(aLeft) * (base + lobeSize * 0.78f), cy + sin(aLeft) * (base + lobeSize * 0.78f))
            sk.point(cx + cos(aMid) * (base + lobeSize), cy + sin(aMid) * (base + lobeSize))
            sk.point(cx + cos(aRight) * (base + lobeSize * 0.78f), cy + sin(aRight) * (base + lobeSize * 0.78f))
        }
        sk.curve(closed = true, steps = 4)
    }

    private companion object {
        const val BUMPS = 14
        const val ARM = 0.088f
        const val FORM_X = -0.032f
        const val FORM_Y = -0.026f
        val SIDES = intArrayOf(-1, 1)
    }
}
