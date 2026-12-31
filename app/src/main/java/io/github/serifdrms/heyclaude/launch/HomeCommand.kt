package io.github.serifdrms.heyclaude.launch

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

/** Google Maps' navigation to the address saved on this phone. */
object HomeCommand {

    const val MAPS_PACKAGE = "com.google.android.apps.maps"

    /** Car, on foot, bicycle: the order in which the settings offer them. */
    private val Modes = listOf("d", "w", "b")

    /** Starts right away, from wherever the phone is. */
    fun navigate(place: String, mode: Int): Intent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("google.navigation:q=" + Uri.encode(place) + "&mode=" + (Modes.getOrNull(mode) ?: Modes.first())),
    ).setPackage(MAPS_PACKAGE)

    /** Shows the place behind a short link in Maps, where the user can copy its address. */
    fun showLink(context: Context, link: String): Boolean {
        // Like tapping the link in a chat: Android hands it to Maps, or to the browser, which leads there.
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(link))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return listOf(view, Intent(view).setPackage(MAPS_PACKAGE)).any { intent ->
            runCatching { context.startActivity(intent) }
                .onFailure { Log.w("HomeCommand", "The link was not opened: ${it.javaClass.simpleName}") }
                .isSuccess
        }
    }
}
