package io.github.serifdrms.heyclaude.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import io.github.serifdrms.heyclaude.settings.AppSettings

/** Colours the Material scheme has no slot for. */
@Immutable
data class Look(
    val background: Color,
    /** The light behind the page and inside the orb, from its bright core to its deep edge. */
    val glow: Color,
    val glowDeep: Color,
    /** Gradient of filled accents, such as the arc. */
    val accentStart: Color,
    val accentEnd: Color,
    val onAccent: Color,
    /** The main pill button. */
    val action: Color,
    val onAction: Color,
    val hairline: Color,
    /** Shadows instead of lines; only in the new style. */
    val relief: Relief? = null,
)

val LocalLook = staticCompositionLocalOf<Look> { error("No look provided") }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** A colour the way the sliders show it: hue 0..360, the others 0..1. */
data class Hsl(val hue: Float, val saturation: Float, val lightness: Float) {
    val color: Color get() = Color.hsl(hue, saturation, lightness)
}

/** The two ends of the accent gradient. */
data class Accent(val start: Hsl, val end: Hsl)

enum class ThemePreset(val accent: Accent?) {
    /** The one the app starts with. */
    VIOLET(Accent(Hsl(260f, 0.6f, 0.57f), Hsl(302f, 0.64f, 0.75f))),
    AMBER(Accent(Hsl(20f, 0.76f, 0.53f), Hsl(41f, 0.95f, 0.64f))),
    GREEN(Accent(Hsl(164f, 0.62f, 0.34f), Hsl(138f, 0.52f, 0.64f))),
    BLUE(Accent(Hsl(224f, 0.74f, 0.55f), Hsl(196f, 0.84f, 0.68f))),
    ROSE(Accent(Hsl(338f, 0.68f, 0.54f), Hsl(14f, 0.9f, 0.76f))),

    /** The phone's own palette. */
    PHONE(null),

    /** The user's own two colours. */
    CUSTOM(null),
}

/** The chosen look. Shared so a change shows at once everywhere. */
object LookChoice {
    private val DEFAULT_CUSTOM = Accent(Hsl(174f, 0.6f, 0.4f), Hsl(52f, 0.85f, 0.68f))

    private class Chosen(settings: AppSettings) {
        var preset by mutableStateOf(
            ThemePreset.entries.firstOrNull { it.name == settings.themeName && (it != ThemePreset.PHONE || phoneAvailable) }
                ?: ThemePreset.VIOLET,
        )
        var mode by mutableStateOf(ThemeMode.entries.firstOrNull { it.name == settings.themeMode } ?: ThemeMode.SYSTEM)
        var newStyle by mutableStateOf(settings.newStyle)
        var custom by mutableStateOf(parse(settings.customColors) ?: DEFAULT_CUSTOM)
    }

    private var chosen by mutableStateOf<Chosen?>(null)

    private fun get(context: Context): Chosen = chosen ?: Chosen(AppSettings(context)).also { chosen = it }

    fun preset(context: Context): ThemePreset = get(context).preset
    fun mode(context: Context): ThemeMode = get(context).mode
    fun custom(context: Context): Accent = get(context).custom

    /** Whether to show the style that is being tried out. Only Ehilà Test can switch it on. */
    fun newStyle(context: Context): Boolean = get(context).newStyle

    fun setNewStyle(context: Context, value: Boolean) {
        AppSettings(context).newStyle = value
        get(context).newStyle = value
    }

    fun setPreset(context: Context, value: ThemePreset) {
        AppSettings(context).themeName = value.name
        get(context).preset = value
    }

    fun setMode(context: Context, value: ThemeMode) {
        AppSettings(context).themeMode = value.name
        get(context).mode = value
    }

    fun setCustom(context: Context, value: Accent) {
        AppSettings(context).customColors = listOf(value.start, value.end)
            .joinToString(",") { "${it.hue},${it.saturation},${it.lightness}" }
        get(context).custom = value
    }

    /** The two ends of the gradient that belongs to [preset]. */
    fun accentColors(context: Context, preset: ThemePreset = preset(context)): Pair<Color, Color> {
        val accent = if (preset == ThemePreset.CUSTOM) custom(context) else preset.accent
        return when {
            accent != null -> accent.start.color to accent.end.color
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicDarkColorScheme(context).let { it.tertiary to it.primary }
            else -> Color.Gray to Color.LightGray
        }
    }

    /** Reads the settings again, after they were restored from a file. */
    fun reload(context: Context) {
        chosen = Chosen(AppSettings(context))
    }

    val phoneAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    private fun parse(text: String?): Accent? {
        val n = text?.split(",")?.mapNotNull { it.toFloatOrNull()?.takeIf(Float::isFinite) } ?: return null
        if (n.size != 6) return null
        fun hsl(i: Int) = Hsl(n[i].coerceIn(0f, 360f), n[i + 1].coerceIn(0f, 1f), n[i + 2].coerceIn(0f, 1f))
        return Accent(hsl(0), hsl(3))
    }
}
