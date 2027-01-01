package io.github.serifdrms.heyclaude.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.settings.OwnApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The icons to pick from for a command of the user's own, all in the style of the app. [id] is
 * saved, so it must not change. Their names are in the array own_icon_names, in the same order.
 */
internal enum class OwnIcon(val id: String, @DrawableRes val drawable: Int) {
    CHAT("chat", R.drawable.ic_chat),
    MAIL("mail", R.drawable.ic_mail),
    PEOPLE("people", R.drawable.ic_people),
    CALENDAR("calendar", R.drawable.ic_calendar),
    CAMERA("camera", R.drawable.ic_camera),
    PICTURE("picture", R.drawable.ic_picture),
    MUSIC("music", R.drawable.ic_music),
    VIDEO("video", R.drawable.ic_play),
    NEWS("news", R.drawable.ic_news),
    BOOK("book", R.drawable.ic_book),
    WALLET("wallet", R.drawable.ic_wallet),
    CART("cart", R.drawable.ic_cart),
    WORK("work", R.drawable.ic_work),
    FOOD("food", R.drawable.ic_food),
    FITNESS("fitness", R.drawable.ic_fitness),
    GAME("game", R.drawable.ic_game),
    FLIGHT("flight", R.drawable.ic_flight),
    TRAIN("train", R.drawable.ic_train),
    MAP("map", R.drawable.ic_navigation),
    WEATHER("weather", R.drawable.ic_sun),
    WEB("web", R.drawable.ic_web),
    HOME("home", R.drawable.ic_home),
    HEART("heart", R.drawable.ic_heart),
    STAR("star", R.drawable.ic_star),
    ;

    companion object {
        fun of(id: String?): OwnIcon? = entries.firstOrNull { it.id == id }

        /** What fits an app that says what kind it is. */
        fun forCategory(category: Int): OwnIcon? = when (category) {
            ApplicationInfo.CATEGORY_GAME -> GAME
            ApplicationInfo.CATEGORY_AUDIO -> MUSIC
            ApplicationInfo.CATEGORY_VIDEO -> VIDEO
            ApplicationInfo.CATEGORY_IMAGE -> PICTURE
            ApplicationInfo.CATEGORY_SOCIAL -> CHAT
            ApplicationInfo.CATEGORY_NEWS -> NEWS
            ApplicationInfo.CATEGORY_MAPS -> MAP
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> WORK
            else -> null
        }
    }
}

/** What stands for an app: its own symbol in one colour, as for themed icons, or one of ours. */
private class Sign(val own: ImageBitmap?, @DrawableRes val drawable: Int)

/** The icon the user picked for [app] or, until then, the app's own symbol in the colours of the theme. */
@Composable
internal fun OwnCommandIcon(app: OwnApp, on: Boolean) {
    val context = LocalContext.current
    val picked = OwnIcon.of(app.icon)
    val sign by produceState<Sign?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) { signOf(context, app.packageName) }
    }
    CommandIcon(on) { ink ->
        Swap(picked, alignment = Alignment.Center) { shown ->
            if (shown != null) Symbol(shown.drawable, ink) else Swap(sign, alignment = Alignment.Center) { it?.let { Symbol(it, ink) } }
        }
    }
}

@Composable
private fun Symbol(@DrawableRes drawable: Int, ink: Color) =
    Icon(painterResource(drawable), contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))

@Composable
private fun Symbol(sign: Sign, ink: Color) =
    if (sign.own != null) {
        Icon(sign.own, contentDescription = null, tint = ink, modifier = Modifier.size(SettingIconSize))
    } else {
        Symbol(sign.drawable, ink)
    }

private fun signOf(context: Context, app: String): Sign = try {
    val packages = context.packageManager
    val kind = OwnIcon.forCategory(packages.getApplicationInfo(app, 0).category)
    Sign(symbolOf(packages.getApplicationIcon(app) as? AdaptiveIconDrawable), kind?.drawable ?: R.drawable.ic_tiles)
} catch (_: Exception) {
    Sign(null, R.drawable.ic_tiles) // Uninstalled, or an icon that can't be drawn.
}

/** The layer Android colours itself for themed icons. Many apps have one, since Android 13. */
private fun symbolOf(icon: AdaptiveIconDrawable?): ImageBitmap? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return icon?.monochrome?.mutate()?.toBitmap(SYMBOL_PX, SYMBOL_PX)?.asImageBitmap()
}

/** Opens the icons to pick from. [onPick] gets null for the app's own. */
@Composable
internal fun IconChoice(app: OwnApp, onPick: (String?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val names = stringArrayResource(R.array.own_icon_names)
    val picked = OwnIcon.of(app.icon)

    @Composable
    fun Choice(name: String, icon: OwnIcon?, content: @Composable () -> Unit) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .selectable(selected = picked == icon, role = Role.RadioButton) {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onPick(icon?.id)
                }
                .semantics { contentDescription = name },
        ) { content() }
    }

    Column {
        LabelAndAction({ Label(stringResource(R.string.own_icon), stringResource(R.string.own_icon_desc), it, R.drawable.ic_palette) }) {
            PillButton(stringResource(if (open) R.string.own_icon_done else R.string.own_icon_change), { open = !open }, it)
        }
        AnimatedVisibility(open, enter = unfold, exit = fold) {
            FlowRow(Modifier.fillMaxWidth().padding(top = Space.medium).selectableGroup()) {
                Choice(stringResource(R.string.own_icon_app, app.name), null) {
                    OwnCommandIcon(remember(app.packageName) { app.copy(icon = null) }, on = picked == null)
                }
                OwnIcon.entries.forEachIndexed { index, icon ->
                    Choice(names.getOrElse(index) { icon.id }, icon) { CommandIcon(icon.drawable, on = picked == icon) }
                }
            }
        }
    }
}

private const val SYMBOL_PX = 160
