package com.kakauet.dina.ui.theme

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kakauet.dina.R

/*
 * Dina's design tokens. Screens and components read colors, type, shapes, spacing and motion
 * from here (`Dina.colors`, `Dina.type`, …); nothing below ui/theme hardcodes a color.
 */

/**
 * Colors of the hand-drawn character. The same in light and dark, except [aura]:
 * the ink of what is drawn around her on the page (sound lines, z's).
 */
@Immutable
data class CharacterColors(
    val ink: Color,
    val aura: Color,
    val body: Color,
    val bodyShade: Color,
    val bodyLight: Color,
    val leaf: Color,
    val leafShade: Color,
    val belly: Color,
    val cheek: Color,
    val mouth: Color,
    val tongue: Color,
    val shine: Color,
    val spark: Color,
    val sweat: Color,
    val bubble: Color,
    /** Her eyes fade from [ink] at the top to [iris] at the bottom, where [irisLight] reflects. */
    val iris: Color,
    val irisLight: Color,
    /** Leaf tips, where the light falls. */
    val leafLight: Color,
)

val CharacterInk = CharacterColors(
    ink = Color(0xFF263D2E),
    aura = Color(0xFF263D2E),
    body = Color(0xFFBDE3C3),
    bodyShade = Color(0xFF4F8A64),
    bodyLight = Color(0xFFF3FBEE),
    leaf = Color(0xFF93CF7C),
    leafShade = Color(0xFF3F7D45),
    belly = Color(0xFFE7F5DE),
    cheek = Color(0xFFF79C9A),
    mouth = Color(0xFF3A2826),
    tongue = Color(0xFFEE8579),
    shine = Color(0xFFFFFFFF),
    spark = Color(0xFFF4C64A),
    sweat = Color(0xFF9FD7EA),
    bubble = Color(0xFFFFFCF2),
    iris = Color(0xFF3D6E52),
    irisLight = Color(0xFF9AD3A6),
    leafLight = Color(0xFFD4EFB2),
)

@Immutable
data class DinaPalette(
    val isDark: Boolean,
    /** Page canvas, and a faint botanical tint near the top edge. */
    val background: Color,
    val backgroundTint: Color,
    /** Elevated cards; [surfaceAlt] for tonal buttons and segmented tracks; [surfaceSunken] for progress tracks. */
    val surface: Color,
    val surfaceAlt: Color,
    val surfaceSunken: Color,
    /** Ambient radial aura tint behind Dina. */
    val halo: Color,
    val ink: Color,
    val inkMuted: Color,
    /** Subtle hairline borders around cards and dividers. */
    val line: Color,
    /** 3:1 control borders for switches off, unchecked boxes and text fields. */
    val lineStrong: Color,
    /** Subtle soft shadow tint. */
    val shadow: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val onAccentSoft: Color,
    /** Coral-amber: only for things that need attention (ringing timers, warnings). */
    val warm: Color,
    val warmSoft: Color,
    /** Text on [warmSoft]. */
    val onWarm: Color,
    /** Text on a solid [warm] fill. */
    val onWarmFill: Color,
    /** Golden highlight for thinking state and accents. */
    val sun: Color,
    val danger: Color,
    val dangerSoft: Color,
    val dinaBubble: Color,
    val userBubble: Color,
    val onUserBubble: Color,
    val character: CharacterColors = CharacterInk,
)

val LightMeadow = DinaPalette(
    isDark = false,
    background = Color(0xFFF6F7F4),
    backgroundTint = Color(0xFFE8F1EB),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFEDF2EE),
    surfaceSunken = Color(0xFFDEE6E0),
    halo = Color(0xFFCDE6D5),
    ink = Color(0xFF111C16),
    inkMuted = Color(0xFF5A6B60),
    line = Color(0xFFE3E9E4),
    lineStrong = Color(0xFFB5C3B9),
    shadow = Color(0x12111C16),
    accent = Color(0xFF1E6B47),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFDCF0E4),
    onAccentSoft = Color(0xFF11462E),
    warm = Color(0xFFE66337),
    warmSoft = Color(0xFFFFF1EC),
    onWarm = Color(0xFF9A3512),
    onWarmFill = Color(0xFFFFFFFF),
    sun = Color(0xFFF3B749),
    danger = Color(0xFFC93B2B),
    dangerSoft = Color(0xFFFCECE9),
    dinaBubble = Color(0xFFFFFFFF),
    userBubble = Color(0xFF1E6B47),
    onUserBubble = Color(0xFFFFFFFF),
)

val NightMeadow = DinaPalette(
    isDark = true,
    background = Color(0xFF0B100D),
    backgroundTint = Color(0xFF111E17),
    surface = Color(0xFF151D18),
    surfaceAlt = Color(0xFF1E2923),
    surfaceSunken = Color(0xFF28362D),
    halo = Color(0xFF284B37),
    ink = Color(0xFFEEF4EF),
    inkMuted = Color(0xFF92A598),
    line = Color(0xFF243129),
    lineStrong = Color(0xFF4C6255),
    shadow = Color(0x3D000000),
    accent = Color(0xFF64C895),
    onAccent = Color(0xFF062114),
    accentSoft = Color(0xFF193828),
    onAccentSoft = Color(0xFFC3ECD5),
    warm = Color(0xFFF08059),
    warmSoft = Color(0xFF341E16),
    onWarm = Color(0xFFFFD6C7),
    onWarmFill = Color(0xFF1F0A03),
    sun = Color(0xFFF2C15A),
    danger = Color(0xFFF0786C),
    dangerSoft = Color(0xFF361A18),
    dinaBubble = Color(0xFF151D18),
    userBubble = Color(0xFF1D4733),
    onUserBubble = Color(0xFFEEF4EF),
    character = CharacterInk.copy(aura = Color(0xFFCDE5D1)),
)

/** Plus Jakarta Sans: clean geometric-humanist sans-serif with circular forms and OpenType `tnum` (OFL, bundled). */
val PlusJakartaSans = FontFamily(
    Font(R.font.plus_jakarta_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_bold, FontWeight.Bold),
    Font(R.font.plus_jakarta_extrabold, FontWeight.ExtraBold),
)

@Immutable
data class DinaType(
    /** Countdowns and clocks use tabular figures (`tnum`) so digits stay aligned as they tick. */
    val number: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 44.sp,
        letterSpacing = (-0.6).sp, fontFeatureSettings = "tnum",
    ),
    val numberSmall: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 32.sp,
        letterSpacing = (-0.4).sp, fontFeatureSettings = "tnum",
    ),
    val display: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 30.sp,
        letterSpacing = (-0.4).sp,
    ),
    val title: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    val heading: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
    ),
    val state: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp,
        letterSpacing = (-0.3).sp,
    ),
    val bodyLarge: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 23.sp,
    ),
    val body: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp,
    ),
    val bodyStrong: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp,
    ),
    val label: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp,
        fontFeatureSettings = "tnum",
    ),
    val caption: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    val overline: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 15.sp,
        letterSpacing = 0.8.sp,
    ),
    val mono: TextStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp),
    /** How far one-line text may shrink to fit (labels; big numbers; compact pills). */
    val fitMin: TextUnit = 11.sp,
    val numberMin: TextUnit = 20.sp,
    val overlineMin: TextUnit = 8.sp,
)

@Immutable
data class DinaSpacing(
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val s: Dp = 8.dp,
    val m: Dp = 12.dp,
    val l: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    /** Side margin of every screen. */
    val gutter: Dp = 20.dp,
    /** Inside cards and bubbles: text starts [cardX] from the edge; hints under a card line up with it. */
    val cardX: Dp = 18.dp,
    val cardY: Dp = 16.dp,
    /** Between the cards of a list. */
    val stack: Dp = 10.dp,
    /** Between an icon and its label. */
    val iconGap: Dp = 8.dp,
    /** Minimum touch target. */
    val touch: Dp = 48.dp,
)

/** Fixed sizes of icons, the character and controls. */
@Immutable
data class DinaSizes(
    val iconSmall: Dp = 16.dp,
    val icon: Dp = 20.dp,
    val iconLarge: Dp = 22.dp,
    /** Text fields and the round button next to them. */
    val field: Dp = 48.dp,
    val avatar: Dp = 34.dp,
    /** Dina on the voice screen and in the empty chat. */
    val character: Dp = 220.dp,
    val characterSmall: Dp = 136.dp,
    val characterTiny: Dp = 44.dp,
    /** Each look in the picker (Ajustes › Apariencia). */
    val characterCard: Dp = 96.dp,
    val dial: Dp = 76.dp,
    val dialCompact: Dp = 64.dp,
    val dialStroke: Dp = 5.dp,
    val dialStrokeCompact: Dp = 4.2.dp,
    val dialIcon: Dp = 26.dp,
    val dialIconCompact: Dp = 22.dp,
    val switchWidth: Dp = 48.dp,
    val switchHeight: Dp = 28.dp,
    val sliderThumb: Dp = 22.dp,
    /** Progress bar height and the live sound meter. */
    val bar: Dp = 7.dp,
    val meterWidth: Dp = 48.dp,
    val meterHeight: Dp = 20.dp,
    /** Hairline card border and clean zero-offset surface. */
    val stroke: Dp = 1.dp,
    val shadowOffset: Dp = 0.dp,
    /** How far content travels when it appears. */
    val lift: Dp = 12.dp,
    /** Readable line length for bubbles and cards on wide screens. */
    val readable: Dp = 420.dp,
)

@Immutable
data class DinaShapes(
    val card: RoundedCornerShape = RoundedCornerShape(22.dp),
    val control: RoundedCornerShape = RoundedCornerShape(16.dp),
    val bubble: RoundedCornerShape = RoundedCornerShape(20.dp),
    val pill: RoundedCornerShape = RoundedCornerShape(50),
    val cardRadius: Dp = 22.dp,
    val buttonRadius: Dp = 16.dp,
    val bubbleRadius: Dp = 20.dp,
    val chipRadius: Dp = 12.dp,
)

/** A spring: [dampingRatio] < 1 overshoots a little, higher [stiffness] arrives sooner. */
@Immutable
data class DinaSpring(val dampingRatio: Float, val stiffness: Float)

/**
 * Durations in ms and the springs every animation uses. [reduced] follows the system
 * "remove animations" setting; the helpers in `ui/components/Motion.kt` then jump to the end.
 */
@Immutable
data class DinaMotion(
    val reduced: Boolean = false,
    val quick: Int = 140,
    val standard: Int = 240,
    val gentle: Int = 400,
    /** Between items that appear one after another. */
    val stagger: Int = 50,
    /** Loops: the typing dots, the loading shimmer. */
    val loop: Int = 900,
    /** Half a swing of a ringing timer or alarm. */
    val ring: Int = 260,
    /** Dina blending from one expression to the next. */
    val character: Int = 450,
    /** Presses, toggles and markers: fast, barely any bounce. */
    val snappy: DinaSpring = DinaSpring(dampingRatio = 0.78f, stiffness = 920f),
    /** Things that arrive (cards, bubbles, messages): a soft settle. */
    val lively: DinaSpring = DinaSpring(dampingRatio = 0.76f, stiffness = 360f),
    /** Layout: moving list items, sizes, screens sliding. No overshoot. */
    val smooth: DinaSpring = DinaSpring(dampingRatio = 1f, stiffness = 460f),
    /** Values that follow live data (progress, sound level): calm, no overshoot. */
    val calm: DinaSpring = DinaSpring(dampingRatio = 1f, stiffness = 140f),
) {
    /** 0 when motion is reduced, so animations jump to their end. */
    fun ms(duration: Int) = if (reduced) 0 else duration
}

private val LocalPalette = staticCompositionLocalOf { LightMeadow }
private val LocalSpacing = staticCompositionLocalOf { DinaSpacing() }
private val LocalSizes = staticCompositionLocalOf { DinaSizes() }
private val LocalType = staticCompositionLocalOf { DinaType() }
private val LocalShapes = staticCompositionLocalOf { DinaShapes() }
private val LocalMotion = staticCompositionLocalOf { DinaMotion() }

/** Access as `Dina.colors`, `Dina.type`, `Dina.spacing`, `Dina.sizes`, `Dina.shapes`, `Dina.motion` inside composables. */
object Dina {
    val colors: DinaPalette @Composable get() = LocalPalette.current
    val spacing: DinaSpacing @Composable get() = LocalSpacing.current
    val sizes: DinaSizes @Composable get() = LocalSizes.current
    val type: DinaType @Composable get() = LocalType.current
    val shapes: DinaShapes @Composable get() = LocalShapes.current
    val motion: DinaMotion @Composable get() = LocalMotion.current
}

/** True when the system "remove animations" accessibility setting is on, updated live. */
@Composable
fun rememberSystemReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    fun read() = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    var reduced by remember(resolver) { mutableStateOf(read()) }
    DisposableEffect(resolver) {
        reduced = read()
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { reduced = read() }
        }
        resolver.registerContentObserver(uri, false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}

@Composable
fun DinaTheme(palette: DinaPalette = LightMeadow, reducedMotion: Boolean = false, content: @Composable () -> Unit) {
    val base = if (palette.isDark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = palette.accent,
        onPrimary = palette.onAccent,
        primaryContainer = palette.accentSoft,
        onPrimaryContainer = palette.onAccentSoft,
        secondary = palette.accent,
        onSecondary = palette.onAccent,
        background = palette.background,
        onBackground = palette.ink,
        surface = palette.surface,
        onSurface = palette.ink,
        surfaceVariant = palette.surfaceAlt,
        onSurfaceVariant = palette.inkMuted,
        surfaceContainerLowest = palette.background,
        surfaceContainerLow = palette.surface,
        surfaceContainer = palette.surface,
        surfaceContainerHigh = palette.dinaBubble,
        surfaceContainerHighest = palette.surfaceAlt,
        outline = palette.line,
        outlineVariant = palette.line,
        error = palette.danger,
    )
    val type = DinaType()
    val material = Typography(
        bodyLarge = type.body,
        bodyMedium = type.body,
        bodySmall = type.caption,
        labelLarge = type.label,
        labelMedium = type.caption,
        titleLarge = type.heading,
        titleMedium = type.bodyStrong,
        headlineSmall = type.heading,
    )
    val shapes = DinaShapes()
    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalType provides type,
        LocalShapes provides shapes,
        LocalMotion provides DinaMotion(reduced = reducedMotion),
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = material,
            shapes = Shapes(small = shapes.control, medium = shapes.card, large = shapes.card, extraLarge = shapes.card),
            content = content,
        )
    }
}
