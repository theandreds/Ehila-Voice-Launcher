// Modified by andreds; see CHANGELOG.md.
package io.github.serifdrms.heyclaude.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.github.serifdrms.heyclaude.R

private val AmberDark = darkColorScheme(
    primary = Color(0xFFF6A347),
    onPrimary = Color(0xFF2A1206),
    primaryContainer = Color(0xFF4A2A1A),
    onPrimaryContainer = Color(0xFFFFE3D2),
    secondary = Color(0xFFD9C3B5),
    onSecondary = Color(0xFF2B201A),
    secondaryContainer = Color(0xFF342B27),
    onSecondaryContainer = Color(0xFFF3E6DD),
    tertiary = Color(0xFFFBCB73),
    onTertiary = Color(0xFF33190A),
    tertiaryContainer = Color(0xFF45301F),
    onTertiaryContainer = Color(0xFFFFE6D0),
    background = Color(0xFF0E0C0B),
    onBackground = Color(0xFFF7F1EC),
    surface = Color(0xFF0E0C0B),
    onSurface = Color(0xFFF7F1EC),
    surfaceVariant = Color(0xFF322C29),
    onSurfaceVariant = Color(0xFFB3A69E),
    surfaceContainer = Color(0xFF1B1817),
    surfaceContainerHigh = Color(0xFF262220),
    surfaceContainerHighest = Color(0xFF322D2A),
    outline = Color(0xFF857A73),
    outlineVariant = Color(0xFF2F2A27),
    error = Color(0xFFFFB4A6),
    onError = Color(0xFF5F1508),
    errorContainer = Color(0xFF57211A),
    onErrorContainer = Color(0xFFFFDAD3),
)

private val AmberLight = lightColorScheme(
    primary = Color(0xFFB24E1B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFBDCC8),
    onPrimaryContainer = Color(0xFF3B1604),
    secondary = Color(0xFF6E5A4E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEFE2D8),
    onSecondaryContainer = Color(0xFF2B1E16),
    tertiary = Color(0xFFA85F1E),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFCE3CB),
    onTertiaryContainer = Color(0xFF351A02),
    background = Color(0xFFF0EAE5),
    onBackground = Color(0xFF1E1B19),
    surface = Color(0xFFF0EAE5),
    onSurface = Color(0xFF1E1B19),
    surfaceVariant = Color(0xFFE2D9D2),
    onSurfaceVariant = Color(0xFF665C55),
    surfaceContainer = Color(0xFFFBF8F6),
    surfaceContainerHigh = Color(0xFFF3EDE8),
    surfaceContainerHighest = Color(0xFFE8E0DA),
    outline = Color(0xFF8A7D75),
    outlineVariant = Color(0xFFDDD3CB),
)

private fun amberLook(dark: Boolean) = Look(
    background = if (dark) Color(0xFF0E0C0B) else Color(0xFFEAE3DE),
    glow = if (dark) Color(0xFFFBB040) else Color(0xFFF9B548),
    glowDeep = if (dark) Color(0xFFBC5218) else Color(0xFFF3CF92),
    accentStart = Color(0xFFE26C2C),
    accentEnd = Color(0xFFFABD4C),
    onAccent = Color(0xFF2A1206),
    action = if (dark) Color.White else Color(0xFF211F1E),
    onAction = if (dark) Color(0xFF1A1715) else Color.White,
    hairline = if (dark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.8f),
)

private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance()
    val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

/** Moves a freely chosen colour towards light or dark until text in it can be read on [ground]. */
private fun readable(color: Hsl, ground: Color, lighter: Boolean): Color {
    var l = color.lightness
    while (contrast(Hsl(color.hue, color.saturation, l).color, ground) < 4.6f) {
        l += if (lighter) 0.02f else -0.02f
        if (l !in 0f..1f) return if (lighter) Color.White else Color.Black
    }
    return Hsl(color.hue, color.saturation, l).color
}

/** Builds a whole scheme around any two colours, keeping text readable whatever they are. */
private fun accentScheme(accent: Accent, dark: Boolean): ColorScheme {
    val hue = accent.start.hue
    val tint = minOf(accent.start.saturation, 1f)
    fun neutral(lightness: Float, amount: Float = 0.08f) = Color.hsl(hue, amount * tint, lightness)
    val muted = minOf(accent.start.saturation, 0.5f)
    return if (dark) {
        val card = neutral(0.1f)
        darkColorScheme(
            primary = readable(accent.end, card, lighter = true),
            onPrimary = Color.hsl(hue, muted, 0.08f),
            primaryContainer = Color.hsl(hue, muted, 0.2f),
            onPrimaryContainer = Color.hsl(hue, muted, 0.92f),
            secondary = neutral(0.8f, 0.2f),
            onSecondary = neutral(0.14f),
            secondaryContainer = neutral(0.18f, 0.14f),
            onSecondaryContainer = neutral(0.92f, 0.2f),
            tertiary = readable(accent.start, card, lighter = true),
            onTertiary = Color.hsl(hue, muted, 0.08f),
            tertiaryContainer = Color.hsl(accent.end.hue, minOf(accent.end.saturation, 0.5f), 0.2f),
            onTertiaryContainer = Color.hsl(accent.end.hue, minOf(accent.end.saturation, 0.5f), 0.92f),
            background = neutral(0.05f, 0.12f),
            onBackground = neutral(0.95f, 0.2f),
            surface = neutral(0.05f, 0.12f),
            onSurface = neutral(0.95f, 0.2f),
            surfaceVariant = neutral(0.18f),
            onSurfaceVariant = neutral(0.67f, 0.12f),
            surfaceContainer = card,
            surfaceContainerHigh = neutral(0.14f),
            surfaceContainerHighest = neutral(0.18f),
            outline = neutral(0.5f),
            outlineVariant = neutral(0.17f),
        )
    } else {
        val ground = neutral(0.92f, 0.28f)
        lightColorScheme(
            primary = readable(accent.start, ground, lighter = false),
            onPrimary = Color.White,
            primaryContainer = Color.hsl(hue, muted, 0.88f),
            onPrimaryContainer = Color.hsl(hue, muted, 0.12f),
            secondary = neutral(0.38f, 0.2f),
            onSecondary = Color.White,
            secondaryContainer = neutral(0.89f, 0.4f),
            onSecondaryContainer = neutral(0.13f, 0.3f),
            tertiary = readable(accent.end, ground, lighter = false),
            onTertiary = Color.White,
            tertiaryContainer = Color.hsl(accent.end.hue, minOf(accent.end.saturation, 0.5f), 0.89f),
            onTertiaryContainer = Color.hsl(accent.end.hue, minOf(accent.end.saturation, 0.5f), 0.12f),
            background = ground,
            onBackground = neutral(0.11f),
            surface = ground,
            onSurface = neutral(0.11f),
            surfaceVariant = neutral(0.86f, 0.2f),
            onSurfaceVariant = neutral(0.36f, 0.12f),
            surfaceContainer = neutral(0.975f, 0.4f),
            surfaceContainerHigh = neutral(0.94f, 0.3f),
            surfaceContainerHighest = neutral(0.88f, 0.25f),
            outline = neutral(0.5f),
            outlineVariant = neutral(0.84f, 0.2f),
        )
    }
}

private fun accentLook(accent: Accent, scheme: ColorScheme, dark: Boolean): Look {
    val start = accent.start.color
    val end = accent.end.color
    return Look(
        background = if (dark) scheme.background else lerp(scheme.background, Color.Black, 0.03f),
        glow = end,
        glowDeep = if (dark) lerp(start, Color.Black, 0.25f) else lerp(start, Color.White, 0.5f),
        accentStart = start,
        accentEnd = end,
        onAccent = if (lerp(start, end, 0.5f).luminance() > 0.3f) Color.hsl(accent.start.hue, 0.4f, 0.08f) else Color.White,
        action = if (dark) Color.White else scheme.onSurface,
        onAction = if (dark) scheme.background else Color.White,
        hairline = if (dark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.8f),
    )
}

private fun phoneLook(scheme: ColorScheme, dark: Boolean) = Look(
    background = scheme.background,
    glow = scheme.primary,
    glowDeep = if (dark) scheme.primaryContainer else lerp(scheme.primaryContainer, scheme.primary, 0.25f),
    accentStart = lerp(scheme.primary, scheme.tertiary, 0.6f),
    accentEnd = scheme.primary,
    onAccent = scheme.onPrimary,
    action = scheme.onSurface,
    onAction = scheme.surface,
    hairline = scheme.onSurface.copy(alpha = 0.07f),
)

// Manrope, SIL Open Font License 1.1; see NOTICE.
private val Manrope = FontFamily(
    Font(R.font.manrope_light, FontWeight.Light),
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
)

private fun style(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) = TextStyle(
    fontFamily = Manrope, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = spacing.sp,
)

private val Type = Typography(
    displayLarge = style(68, 74, FontWeight.Light, -2.0),
    displayMedium = style(52, 58, FontWeight.Light, -1.5),
    displaySmall = style(40, 46, FontWeight.Light, -1.0),
    headlineLarge = style(34, 40, FontWeight.Light, -0.8),
    headlineMedium = style(30, 37, FontWeight.Light, -0.6),
    headlineSmall = style(24, 30, FontWeight.Normal, -0.4),
    titleLarge = style(21, 28, FontWeight.Medium, -0.2),
    titleMedium = style(16, 22, FontWeight.SemiBold),
    titleSmall = style(14, 20, FontWeight.SemiBold),
    bodyLarge = style(16, 24, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(12, 18, FontWeight.Normal),
    labelLarge = style(14, 20, FontWeight.Medium),
    labelMedium = style(12, 16, FontWeight.Medium),
    labelSmall = style(11, 16, FontWeight.Medium),
)

@Composable
fun EhilaTheme(overlay: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val mode = LookChoice.mode(context)
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val preset = LookChoice.preset(context)
    val accent = if (preset == ThemePreset.CUSTOM) LookChoice.custom(context) else preset.accent
    val chosen = remember(preset, accent, dark, context) {
        val (colors, look) = when {
            preset == ThemePreset.PHONE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                scheme to phoneLook(scheme, dark)
            }
            preset == ThemePreset.AMBER || accent == null ->
                (if (dark) AmberDark else AmberLight) to amberLook(dark)
            else -> accentScheme(accent, dark).let { it to accentLook(accent, it, dark) }
        }
        Dress(colors, look, dark)
    }

    Redress(chosen) { worn ->
        // The clock and icons of the status bar have to follow the app's own choice, not the phone's.
        val view = LocalView.current
        if (!view.isInEditMode && !overlay) {
            SideEffect {
                val activity = view.context as? Activity ?: return@SideEffect
                val window = activity.window
                window.setBackgroundDrawable(ColorDrawable(worn.look.background.toArgb()))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // Android remembers this for the next start, so that opens on the right ground too.
                    activity.splashScreen.setSplashScreenTheme(
                        when (mode) {
                            ThemeMode.SYSTEM -> R.style.Theme_Ehila
                            ThemeMode.LIGHT -> R.style.Theme_Ehila_Light
                            ThemeMode.DARK -> R.style.Theme_Ehila_Dark
                        },
                    )
                }
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !worn.dark
                    isAppearanceLightNavigationBars = !worn.dark
                }
            }
        }

        CompositionLocalProvider(LocalLook provides worn.look) {
            MaterialTheme(colorScheme = worn.colors, typography = Type, content = content)
        }
    }
}
