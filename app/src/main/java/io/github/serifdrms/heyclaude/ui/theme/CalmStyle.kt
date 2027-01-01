package io.github.serifdrms.heyclaude.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight

/*
 * The new style that Ehilà Test can switch to: one quiet grey from edge to edge, from which cards
 * and buttons are raised or into which they are pressed, black type, and a dial for the
 * microphone. The accent of the chosen theme only shows where something is on.
 */

/** The two shadows that make a surface stand out of the ground or sink into it. */
@Immutable
data class Relief(val shade: Color, val light: Color)

/** All greys without a tint. Text on them keeps a contrast of at least 4.5 to 1. */
internal fun calmScheme(dark: Boolean): ColorScheme = if (dark) {
    val ground = Color(0xFF2B2C2F)
    val ink = Color(0xFFF1F1F2)
    val sunken = Color(0xFF222326)
    darkColorScheme(
        primary = ink,
        onPrimary = ground,
        primaryContainer = Color(0xFF3A3B3F),
        onPrimaryContainer = ink,
        secondary = Color(0xFFD0D1D4),
        onSecondary = ground,
        secondaryContainer = Color(0xFF3A3B3F),
        onSecondaryContainer = ink,
        tertiary = Color(0xFFD0D1D4),
        onTertiary = ground,
        tertiaryContainer = Color(0xFF3A3B3F),
        onTertiaryContainer = ink,
        background = ground,
        onBackground = ink,
        surface = ground,
        onSurface = ink,
        surfaceVariant = sunken,
        onSurfaceVariant = Color(0xFFB9BABE),
        surfaceContainer = ground,
        surfaceContainerHigh = ground,
        surfaceContainerHighest = sunken,
        outline = Color(0xFF8C8D92),
        outlineVariant = Color(0xFF3D3E42),
    )
} else {
    val ground = Color(0xFFE2E2E4)
    val ink = Color(0xFF17181A)
    val sunken = Color(0xFFD5D5D8)
    lightColorScheme(
        primary = ink,
        onPrimary = Color.White,
        primaryContainer = sunken,
        onPrimaryContainer = ink,
        secondary = Color(0xFF3E4044),
        onSecondary = Color.White,
        secondaryContainer = sunken,
        onSecondaryContainer = ink,
        tertiary = Color(0xFF3E4044),
        onTertiary = Color.White,
        tertiaryContainer = sunken,
        onTertiaryContainer = ink,
        background = ground,
        onBackground = ink,
        surface = ground,
        onSurface = ink,
        surfaceVariant = sunken,
        onSurfaceVariant = Color(0xFF55575C),
        surfaceContainer = ground,
        surfaceContainerHigh = ground,
        surfaceContainerHighest = sunken,
        outline = Color(0xFF77797E),
        outlineVariant = Color(0xFFCBCBCF),
    )
}

internal fun calmLook(accent: Pair<Color, Color>, scheme: ColorScheme, dark: Boolean): Look {
    val (start, end) = accent
    return Look(
        background = scheme.background,
        glow = end,
        glowDeep = start,
        accentStart = start,
        accentEnd = end,
        onAccent = if (lerp(start, end, 0.5f).luminance() > 0.3f) Color(0xFF17181A) else Color.White,
        action = scheme.onSurface,
        onAction = scheme.background,
        // Shadows set things apart here, not lines.
        hairline = Color.Transparent,
        relief = if (dark) {
            Relief(shade = Color(0xCC131416), light = Color(0x8C46484D))
        } else {
            Relief(shade = Color(0xB3A6A8B0), light = Color(0xF2FFFFFF))
        },
    )
}

/** The usual sizes, a little less thin: on grey, the thinnest weight would be hard to read. */
internal fun calmType(type: Typography): Typography {
    fun regular(style: TextStyle) =
        style.copy(fontWeight = FontWeight.Normal)
    fun medium(style: TextStyle) =
        style.copy(fontWeight = FontWeight.Medium)
    return type.copy(
        displayLarge = regular(type.displayLarge),
        displayMedium = regular(type.displayMedium),
        displaySmall = regular(type.displaySmall),
        headlineLarge = regular(type.headlineLarge),
        headlineMedium = regular(type.headlineMedium),
        titleMedium = medium(type.titleMedium),
        titleSmall = medium(type.titleSmall),
    )
}
