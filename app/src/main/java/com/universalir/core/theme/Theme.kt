package com.universalir.core.theme

import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalir.data.repository.AccentTheme
import com.universalir.data.repository.ButtonSize
import com.universalir.data.repository.ThemeMode

/** Colour tokens: neutral surfaces, one accent, explicit success/warning/error. */
object Palette {
    val Accent = Color(0xFF2F6BFF)
    val AccentDark = Color(0xFF8AA8FF)
    val Ink = Color(0xFF0E1116)
    val Graphite = Color(0xFF161A21)
    val Slate = Color(0xFF1F242D)
    val SlateHigh = Color(0xFF2A303B)
    val Mist = Color(0xFFF6F7F9)
    val Cloud = Color(0xFFFFFFFF)
    val Fog = Color(0xFFE9ECF1)
    val Success = Color(0xFF1E9E61)
    val SuccessDark = Color(0xFF5BD69A)
    val Warning = Color(0xFFB7791F)
    val WarningDark = Color(0xFFF2C14E)
    val Error = Color(0xFFD93A3A)
    val ErrorDark = Color(0xFFFF8A80)
    val Cool = Color(0xFF3B82F6)
    val Heat = Color(0xFFF97316)
}

@Immutable
data class StatusColors(val success: Color, val warning: Color, val error: Color, val cool: Color, val heat: Color)

@Immutable
data class Spacing(val xs: Dp = 4.dp, val s: Dp = 8.dp, val m: Dp = 12.dp, val l: Dp = 16.dp, val xl: Dp = 24.dp, val xxl: Dp = 32.dp)

@Immutable
data class RemoteMetrics(
    val button: Dp, val padSize: Dp, val iconSize: Dp,
    /** Largest key of a grid remote, and the space between keys. */
    val gridCell: Dp = 88.dp, val gridGap: Dp = 12.dp,
)

val LocalStatusColors = staticCompositionLocalOf { StatusColors(Palette.Success, Palette.Warning, Palette.Error, Palette.Cool, Palette.Heat) }
val LocalSpacing = staticCompositionLocalOf { Spacing() }
val LocalRemoteMetrics = staticCompositionLocalOf { RemoteMetrics(64.dp, 220.dp, 26.dp) }

private val LightColors: ColorScheme = lightColorScheme(
    primary = Palette.Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE5FF),
    onPrimaryContainer = Color(0xFF0A2A80),
    secondary = Color(0xFF4A5468),
    onSecondary = Color.White,
    secondaryContainer = Palette.Fog,
    onSecondaryContainer = Palette.Ink,
    background = Palette.Mist,
    onBackground = Palette.Ink,
    surface = Palette.Cloud,
    onSurface = Palette.Ink,
    surfaceVariant = Palette.Fog,
    onSurfaceVariant = Color(0xFF4A5468),
    surfaceTint = Palette.Accent,
    surfaceBright = Palette.Cloud,
    surfaceDim = Color(0xFFE2E6EC),
    surfaceContainerLowest = Palette.Cloud,
    surfaceContainerLow = Color(0xFFFAFBFC),
    surfaceContainer = Palette.Cloud,
    surfaceContainerHigh = Color(0xFFF0F2F5),
    surfaceContainerHighest = Palette.Fog,
    inverseSurface = Color(0xFF1F242D),
    inverseOnSurface = Color(0xFFE6E9EF),
    inversePrimary = Palette.AccentDark,
    tertiary = Color(0xFF0E9F9A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCDF3F0),
    onTertiaryContainer = Color(0xFF00403D),
    outline = Color(0xFFC5CBD5),
    outlineVariant = Color(0xFFE1E5EB),
    error = Palette.Error,
    onError = Color.White,
    errorContainer = Color(0xFFFDE2E2),
    onErrorContainer = Color(0xFF5C0F0F),
    scrim = Color.Black,
)

private val DarkColors: ColorScheme = darkColorScheme(
    primary = Palette.AccentDark,
    onPrimary = Color(0xFF00205F),
    primaryContainer = Color(0xFF1D3A8A),
    onPrimaryContainer = Color(0xFFDCE5FF),
    secondary = Color(0xFFB7C0D0),
    onSecondary = Palette.Ink,
    secondaryContainer = Palette.SlateHigh,
    onSecondaryContainer = Color(0xFFE6E9EF),
    background = Palette.Ink,
    onBackground = Color(0xFFE6E9EF),
    surface = Palette.Graphite,
    onSurface = Color(0xFFE6E9EF),
    surfaceVariant = Palette.Slate,
    onSurfaceVariant = Color(0xFFA9B2C1),
    surfaceTint = Palette.AccentDark,
    surfaceBright = Palette.SlateHigh,
    surfaceDim = Palette.Ink,
    surfaceContainerLowest = Color(0xFF0A0C10),
    surfaceContainerLow = Color(0xFF13171D),
    surfaceContainer = Palette.Graphite,
    surfaceContainerHigh = Palette.Slate,
    surfaceContainerHighest = Palette.SlateHigh,
    inverseSurface = Color(0xFFE6E9EF),
    inverseOnSurface = Palette.Ink,
    inversePrimary = Palette.Accent,
    tertiary = Color(0xFF5EDDD6),
    onTertiary = Color(0xFF00302E),
    tertiaryContainer = Color(0xFF0B4F4B),
    onTertiaryContainer = Color(0xFFCDF3F0),
    outline = Color(0xFF3C4452),
    outlineVariant = Color(0xFF2A303B),
    error = Palette.ErrorDark,
    onError = Color(0xFF5C0F0F),
    errorContainer = Color(0xFF5C1A1A),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color.Black,
)

private val AppTypography = Typography(
    displayLarge = TextStyle(fontSize = 88.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp),
    displaySmall = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Every text style at the user's text size, optionally bolder. Scaling the styles also reaches dialogs, sheets and menus. */
private fun Typography.adapted(scale: Float, bold: Boolean): Typography {
    if (scale == 1f && !bold) return this
    fun TextStyle.fit(limit: Float = scale) = copy(
        fontSize = fontSize * limit,
        lineHeight = if (lineHeight.isSp) lineHeight * limit else lineHeight,
        fontWeight = if (bold) FontWeight(((fontWeight ?: FontWeight.Normal).weight + 200).coerceAtMost(900)) else fontWeight,
    )
    // Text that is already very large grows less, so it still fits.
    val big = 1f + (scale - 1f) * 0.45f
    return copy(
        displayLarge = displayLarge.fit(), displayMedium = displayMedium.fit(big), displaySmall = displaySmall.fit(big),
        headlineLarge = headlineLarge.fit(big), headlineMedium = headlineMedium.fit(big), headlineSmall = headlineSmall.fit(big),
        titleLarge = titleLarge.fit(), titleMedium = titleMedium.fit(), titleSmall = titleSmall.fit(),
        bodyLarge = bodyLarge.fit(), bodyMedium = bodyMedium.fit(), bodySmall = bodySmall.fit(),
        labelLarge = labelLarge.fit(), labelMedium = labelMedium.fit(), labelSmall = labelSmall.fit(),
    )
}

/** Stronger text, borders and accent (at least 7:1 for text) on plain black or white. */
private fun ColorScheme.highContrast(dark: Boolean): ColorScheme {
    val ink = if (dark) Color.White else Color.Black
    val paper = if (dark) Color.Black else Color.White
    val card = if (dark) Color(0xFF101010) else Color.White
    val raised = if (dark) Color(0xFF1C1C1C) else Color(0xFFEDEDED)
    val strong = androidx.compose.ui.graphics.lerp(primary, ink, 0.45f)
    return copy(
        primary = strong, onPrimary = paper, primaryContainer = strong, onPrimaryContainer = paper,
        secondaryContainer = raised, onSecondaryContainer = ink,
        background = paper, onBackground = ink, surface = card, onSurface = ink, surfaceVariant = raised, onSurfaceVariant = ink,
        surfaceContainerLowest = paper, surfaceContainerLow = card, surfaceContainer = card, surfaceContainerHigh = raised, surfaceContainerHighest = raised,
        outline = ink, outlineVariant = ink.copy(alpha = 0.72f),
        error = if (dark) Color(0xFFFFB4AB) else Color(0xFF8C0009),
    )
}

/** Resolves the user's theme choice against the system setting. */
@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** Accent palettes: (light primary, light container, dark primary, dark container). */
private fun accentColors(a: AccentTheme, custom: Color): List<Color> = when (a) {
    // A user colour: the colour itself in light mode, a lighter tint in dark mode, containers mixed from it.
    AccentTheme.CUSTOM -> listOf(custom, androidx.compose.ui.graphics.lerp(custom, Color.White, 0.82f),
        androidx.compose.ui.graphics.lerp(custom, Color.White, 0.35f), androidx.compose.ui.graphics.lerp(custom, Color.Black, 0.55f))
    AccentTheme.BLUE, AccentTheme.DYNAMIC -> listOf(Palette.Accent, Color(0xFFDCE5FF), Palette.AccentDark, Color(0xFF1D3A8A))
    AccentTheme.TEAL -> listOf(Color(0xFF00897B), Color(0xFFCDEFEA), Color(0xFF5EDDD6), Color(0xFF0B4F4B))
    AccentTheme.VIOLET -> listOf(Color(0xFF6D4AFF), Color(0xFFE6DEFF), Color(0xFFB9A7FF), Color(0xFF3F2A9E))
    AccentTheme.ORANGE -> listOf(Color(0xFFE8590C), Color(0xFFFFE1CF), Color(0xFFFFA472), Color(0xFF7A2E05))
    AccentTheme.ROSE -> listOf(Color(0xFFD6336C), Color(0xFFFFD9E4), Color(0xFFFF8FB1), Color(0xFF7A1A3C))
    AccentTheme.GREEN -> listOf(Color(0xFF2B8A3E), Color(0xFFD3F5DA), Color(0xFF7BE08F), Color(0xFF155724))
}

/** Colour scheme for a theme choice: accent on the base palette, wallpaper colours, optional pure black. */
@Composable
fun appColorScheme(dark: Boolean, accent: AccentTheme, pureBlack: Boolean, custom: Color = Palette.Accent): ColorScheme {
    val context = androidx.compose.ui.platform.LocalContext.current
    val base = if (accent == AccentTheme.DYNAMIC && android.os.Build.VERSION.SDK_INT >= 31) {
        if (dark) androidx.compose.material3.dynamicDarkColorScheme(context) else androidx.compose.material3.dynamicLightColorScheme(context)
    } else {
        val (lp, lc, dp, dc) = accentColors(accent, custom)
        // Text on the primary colour must stay readable for any custom colour.
        fun on(c: Color) = if (c.luminance() > 0.5f) Color(0xFF101418) else Color.White
        // Neutrals carry a hint of the accent, so backgrounds, cards, chips and the system bars share the theme's colour.
        fun tint(c: Color, accentColor: Color, amount: Float) = androidx.compose.ui.graphics.lerp(c, accentColor, amount)
        if (dark) DarkColors.copy(
            primary = dp, onPrimary = on(dp), primaryContainer = dc, onPrimaryContainer = Color.White, surfaceTint = dp, inversePrimary = lp,
            background = tint(Color(0xFF0C0F14), dp, 0.04f), surface = tint(Palette.Graphite, dp, 0.05f),
            surfaceDim = tint(Color(0xFF0C0F14), dp, 0.04f), surfaceBright = tint(Palette.SlateHigh, dp, 0.08f),
            surfaceContainerLowest = tint(Color(0xFF090B0F), dp, 0.03f), surfaceContainerLow = tint(Color(0xFF13171D), dp, 0.05f),
            surfaceContainer = tint(Palette.Graphite, dp, 0.06f), surfaceContainerHigh = tint(Palette.Slate, dp, 0.07f),
            surfaceContainerHighest = tint(Palette.SlateHigh, dp, 0.08f), surfaceVariant = tint(Palette.Slate, dp, 0.07f),
            secondaryContainer = tint(Palette.SlateHigh, dp, 0.22f), onSecondaryContainer = Color(0xFFEDF0F6),
            outline = tint(Color(0xFF3C4452), dp, 0.12f), outlineVariant = tint(Color(0xFF2A303B), dp, 0.10f),
            onSurfaceVariant = Color(0xFFB3BCCB),
        )
        else LightColors.copy(
            primary = lp, onPrimary = on(lp), primaryContainer = lc, onPrimaryContainer = Color(0xFF101418), surfaceTint = lp, inversePrimary = dp,
            background = tint(Palette.Mist, lp, 0.03f), surfaceContainerLow = tint(Color(0xFFFAFBFC), lp, 0.02f),
            surfaceContainerHigh = tint(Color(0xFFF0F2F5), lp, 0.04f), surfaceContainerHighest = tint(Palette.Fog, lp, 0.05f),
            surfaceVariant = tint(Palette.Fog, lp, 0.05f), secondaryContainer = tint(Palette.Fog, lp, 0.14f),
            outlineVariant = tint(Color(0xFFE1E5EB), lp, 0.06f),
        )
    }
    if (!dark || !pureBlack) return base
    // AMOLED: true black backgrounds, slightly lifted cards so surfaces stay distinguishable.
    return base.copy(
        background = Color.Black, surface = Color(0xFF0A0A0A), surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF080808), surfaceContainer = Color(0xFF0E0E0E),
        surfaceContainerHigh = Color(0xFF161616), surfaceContainerHighest = Color(0xFF1E1E1E), surfaceVariant = Color(0xFF161616),
    )
}

@Composable
fun UniversalIrTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    buttonSize: ButtonSize = ButtonSize.MEDIUM,
    accent: AccentTheme = AccentTheme.BLUE,
    pureBlack: Boolean = false,
    customAccent: Long = 0xFF2F6BFF,
    glass: Boolean = false,
    textScale: Int = 100,
    boldText: Boolean = false,
    highContrast: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = themeMode.isDark()
    val status = if (dark) StatusColors(Palette.SuccessDark, Palette.WarningDark, Palette.ErrorDark, Color(0xFF7FB0FF), Color(0xFFFFA25C))
    else StatusColors(Palette.Success, Palette.Warning, Palette.Error, Palette.Cool, Palette.Heat)
    val metrics = when (buttonSize) {
        ButtonSize.SMALL -> RemoteMetrics(56.dp, 196.dp, 22.dp, gridCell = 60.dp)
        ButtonSize.MEDIUM -> RemoteMetrics(64.dp, 220.dp, 26.dp)
        ButtonSize.LARGE -> RemoteMetrics(76.dp, 252.dp, 30.dp, gridCell = 104.dp, gridGap = 8.dp)
        ButtonSize.EXTRA_LARGE -> RemoteMetrics(92.dp, 288.dp, 38.dp, gridCell = 132.dp, gridGap = 4.dp)
    }
    CompositionLocalProvider(LocalStatusColors provides status, LocalSpacing provides Spacing(), LocalRemoteMetrics provides metrics) {
        // See-through cards lower contrast, so high contrast switches the glass look off.
        val seeThrough = glass && !highContrast
        val scheme = appColorScheme(dark, accent, pureBlack && !seeThrough, Color(customAccent))
            .let { if (highContrast) it.highContrast(dark) else if (seeThrough) it.glass(dark) else it }
        val typography = androidx.compose.runtime.remember(textScale, boldText) { AppTypography.adapted(textScale / 100f, boldText) }
        MaterialTheme(colorScheme = scheme, typography = typography, shapes = AppShapes) {
            if (seeThrough) GlassBackdrop(dark, content) else content()
        }
    }
}

/** True while the Glass theme is on (surfaces are see-through over [GlassBackdrop]). */
val LocalGlass = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Glass theme: the page background becomes transparent (the backdrop shows through) and surfaces turn
 * translucent. Sheets, dialogs and menus (the higher containers) stay nearly opaque so text on them is readable.
 */
private fun ColorScheme.glass(dark: Boolean): ColorScheme {
    // Only cards sitting on the page (surface, surfaceContainerLowest) are see-through. Menus, sheets, dialogs and
    // other containers (Low..Highest) stay almost solid so their text is always readable.
    val tint = if (dark) Color(0xFF161D2E) else Color(0xFFFFFFFF)
    fun solid(c: Color) = c.copy(alpha = 0.97f)
    return copy(
        background = Color.Transparent,
        surface = tint.copy(alpha = if (dark) 0.68f else 0.74f),
        surfaceContainerLowest = tint.copy(alpha = if (dark) 0.58f else 0.66f),
        surfaceContainerLow = solid(if (dark) Color(0xFF1A2235) else Color(0xFFF7F9FE)),
        surfaceContainer = solid(if (dark) Color(0xFF1E2639) else Color(0xFFF2F5FC)),
        surfaceContainerHigh = solid(if (dark) Color(0xFF242C40) else Color(0xFFECF0F9)),
        surfaceContainerHighest = solid(if (dark) Color(0xFF2B3449) else Color(0xFFE6EBF6)),
        surfaceVariant = solid(if (dark) Color(0xFF242C40) else Color(0xFFECF0F9)),
        surfaceBright = solid(if (dark) Color(0xFF2B3449) else Color(0xFFFFFFFF)),
        surfaceDim = solid(if (dark) Color(0xFF111725) else Color(0xFFE2E7F2)),
        outlineVariant = (if (dark) Color.White else Color(0xFF7C88A6)).copy(alpha = 0.28f),
    )
}

/** Soft colour blobs from the accent behind everything, so the translucent surfaces read as frosted glass. */
@Composable
private fun GlassBackdrop(dark: Boolean, content: @Composable () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val base = if (dark) Color(0xFF0A0E1A) else Color(0xFFE9EEFA)
    androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier.fillMaxSize().background(base).drawBehind {
            val r = size.maxDimension
            drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(primary.copy(alpha = if (dark) 0.32f else 0.22f), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(size.width * 0.1f, size.height * 0.08f), radius = r * 0.6f),
                radius = r * 0.6f, center = androidx.compose.ui.geometry.Offset(size.width * 0.1f, size.height * 0.08f))
            drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(tertiary.copy(alpha = if (dark) 0.24f else 0.18f), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(size.width * 0.95f, size.height * 0.55f), radius = r * 0.55f),
                radius = r * 0.55f, center = androidx.compose.ui.geometry.Offset(size.width * 0.95f, size.height * 0.55f))
            drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(primary.copy(alpha = if (dark) 0.18f else 0.14f), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(size.width * 0.3f, size.height * 1.0f), radius = r * 0.5f),
                radius = r * 0.5f, center = androidx.compose.ui.geometry.Offset(size.width * 0.3f, size.height * 1.0f))
        },
    ) { androidx.compose.runtime.CompositionLocalProvider(LocalGlass provides true) { content() } }
}
