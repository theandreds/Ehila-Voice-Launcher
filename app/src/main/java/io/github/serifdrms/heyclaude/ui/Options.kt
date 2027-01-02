package io.github.serifdrms.heyclaude.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import kotlinx.coroutines.delay

private const val HOME = 0
private const val VOICE = 1
private const val SETTINGS = 2

/**
 * Every option that can be searched for, in the order they are suggested. To add one, list it here
 * and mark the element on the page with [findable]. [words] are further search terms, in all
 * languages at once.
 */
internal enum class Option(
    val page: Int,
    @DrawableRes val icon: Int,
    @StringRes val title: Int,
    @StringRes val words: Int,
    /** The section of the settings page it is in. */
    val section: Section? = null,
) {
    THEME(SETTINGS, R.drawable.ic_palette, R.string.search_theme, R.string.words_theme, Section.LOOK),
    TILE(SETTINGS, R.drawable.ic_tiles, R.string.tile_title, R.string.words_tile, Section.SHADE),
    SENSITIVITY(HOME, R.drawable.ic_waves, R.string.sensitivity_title, R.string.words_sensitivity),
    CAR(HOME, R.drawable.ic_car, R.string.car_title, R.string.words_car),
    CAR_AUTO(SETTINGS, R.drawable.ic_bluetooth, R.string.car_auto_title, R.string.words_car_auto, Section.CAR),
    CAR_MUSIC(SETTINGS, R.drawable.ic_music, R.string.car_music_title, R.string.words_car_music, Section.CAR),
    BACKUP(SETTINGS, R.drawable.ic_line_save, R.string.group_backup, R.string.words_backup, Section.BACKUP),
    MODE(SETTINGS, R.drawable.ic_sun, R.string.search_mode, R.string.words_mode, Section.LOOK),
    OPENING(SETTINGS, R.drawable.ic_line_voice, R.string.group_opening, R.string.words_opening, Section.OPENING),
    OPENING_TEST(SETTINGS, R.drawable.ic_flask, R.string.launch_test_title, R.string.words_opening_test, Section.OPENING),
    WAY_HOME(VOICE, R.drawable.ic_navigation, R.string.home_title, R.string.words_home),
    MUSIC(VOICE, R.drawable.ic_music, R.string.music_title, R.string.words_music),
    PHONE(VOICE, R.drawable.ic_call, R.string.phone_title, R.string.words_phone),
    WHATSAPP(VOICE, R.drawable.ic_chat, R.string.whatsapp_phrase, R.string.words_whatsapp),
    OWN(VOICE, R.drawable.ic_add, R.string.own_add, R.string.words_own),
    LOCKED(SETTINGS, R.drawable.ic_lock, R.string.locked_title, R.string.words_locked, Section.BEHAVIOUR),
    HOURS(SETTINGS, R.drawable.ic_moon, R.string.hours_title, R.string.words_hours, Section.BEHAVIOUR),
    IDLE(SETTINGS, R.drawable.ic_battery, R.string.idle_title, R.string.words_idle, Section.BEHAVIOUR),
    AUTO_START(SETTINGS, R.drawable.ic_power, R.string.auto_start_title, R.string.words_auto_start, Section.BEHAVIOUR),
    VIBRATE(SETTINGS, R.drawable.ic_vibration, R.string.vibrate_title, R.string.words_vibrate, Section.BEHAVIOUR),
    SOUND(SETTINGS, R.drawable.ic_sound, R.string.sound_title, R.string.words_sound, Section.BEHAVIOUR),
    GLOW(SETTINGS, R.drawable.ic_glow, R.string.glow_title, R.string.words_glow, Section.BEHAVIOUR),
    COOLDOWN(SETTINGS, R.drawable.ic_timer, R.string.search_cooldown, R.string.words_cooldown, Section.BEHAVIOUR),
    NOTIFICATION(SETTINGS, R.drawable.ic_bell, R.string.notification_toggle, R.string.words_notification, Section.SHADE),
    PHRASE(VOICE, R.drawable.ic_chat, R.string.group_phrase, R.string.words_phrase),
    TRAINING(VOICE, R.drawable.ic_mic, R.string.train_title, R.string.words_training),
    PHRASE_TEST(VOICE, R.drawable.ic_mic, R.string.test_title, R.string.words_phrase_test),
    SETUP(SETTINGS, R.drawable.ic_line_book, R.string.setup_title, R.string.words_setup, Section.SETUP),
    RESET(SETTINGS, R.drawable.ic_reset, R.string.reset_title, R.string.words_reset, Section.BACKUP),
    LANGUAGE(SETTINGS, R.drawable.ic_line_letters, R.string.group_language, R.string.words_language, Section.LANGUAGE),
    HELP(SETTINGS, R.drawable.ic_line_question, R.string.group_help, R.string.words_help, Section.HELP),
    UNHEARD(SETTINGS, R.drawable.ic_mic_off, R.string.help_unheard, R.string.words_unheard, Section.HELP),
    ABOUT(SETTINGS, R.drawable.ic_line_info, R.string.group_about, R.string.words_about, Section.ABOUT),
    SHARE(SETTINGS, R.drawable.ic_line_share, R.string.group_share, R.string.words_share, Section.SHARE),
    SUPPORT(SETTINGS, R.drawable.ic_line_cup, R.string.group_support, R.string.words_support, Section.SUPPORT),
    FEEDBACK(SETTINGS, R.drawable.ic_line_chat, R.string.group_feedback, R.string.words_feedback, Section.FEEDBACK),
    ;

    /** Where it is, as shown below a search result. */
    @get:StringRes
    val place: Int
        get() = when {
            section != null && section.title != title -> section.title
            page == HOME -> R.string.tab_home
            page == VOICE -> R.string.tab_voice
            else -> R.string.tab_settings
        }

    /** Whether it is shown on this phone and in this build. */
    val available: Boolean
        get() = when (this) {
            LANGUAGE -> languageChoiceAvailable
            SHARE -> Support.install != null
            SUPPORT -> Support.donations.isNotEmpty()
            FEEDBACK -> Support.issues != null
            else -> true
        }
}

/** Knows where each option is on its page, scrolls to it and lights it up for a moment. */
@OptIn(ExperimentalFoundationApi::class)
internal class OptionFinder {
    class Place {
        val requester = BringIntoViewRequester()
        var size = IntSize.Zero
    }

    val places = Option.entries.associateWith { Place() }
    /** The option that was just led to. What is folded away around it opens. */
    var highlighted by mutableStateOf<Option?>(null)
        private set

    /** Whether it is lit up too, which shows where it is among the others. */
    var lit by mutableStateOf(false)
        private set

    /** The sections of the settings page that are open. */
    val open = mutableStateListOf<Section>()

    /** Opens or closes a section. Only one shortcut is open at a time. */
    fun toggle(section: Section) {
        if (open.remove(section)) return
        if (section.shortcut) open.removeAll { it.shortcut }
        open.add(section)
    }

    /** Opens the section [option] is in and waits until there is something to scroll to. */
    suspend fun unfold(option: Option) {
        val section = option.section ?: return
        if (section in open) return
        toggle(section)
        delay(420)
    }

    /** Only scrolls to it. [margin] in pixels keeps the option clear of the navigation at the bottom. */
    suspend fun reveal(option: Option, margin: Float) {
        val place = places.getValue(option)
        place.requester.bringIntoView(Rect(0f, -margin, place.size.width.toFloat(), place.size.height + margin))
    }

    /** Scrolls to it and, unless the user is only coming back to it, lights it up for a moment. */
    suspend fun show(option: Option, margin: Float, light: Boolean = true) {
        delay(150) // Lets the keyboard and the list of results get out of the way first.
        reveal(option, margin)
        lit = light
        highlighted = option
        delay(1_800)
        if (highlighted == option) highlighted = null
    }
}

internal val LocalOptionFinder = staticCompositionLocalOf { OptionFinder() }

/** Makes the element findable as [option]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.findable(option: Option): Modifier {
    val finder = LocalOptionFinder.current
    val color = LocalLook.current.accentEnd
    val place = finder.places.getValue(option)
    val light = remember { Animatable(0f) }
    val lit = finder.lit && finder.highlighted == option
    LaunchedEffect(lit) { light.animateTo(if (lit) 1f else 0f, tween(if (lit) 350 else 800, easing = FastOutSlowInEasing)) }
    return this
        .bringIntoViewRequester(place.requester)
        .onSizeChanged { place.size = it }
        .drawBehind {
            if (light.value > 0f) {
                val spread = Space.medium.toPx()
                drawRoundRect(
                    color.copy(alpha = 0.24f * light.value),
                    Offset(-spread, -spread),
                    Size(size.width + spread * 2, size.height + spread * 2),
                    CornerRadius(20.dp.toPx()),
                )
            }
        }
}
