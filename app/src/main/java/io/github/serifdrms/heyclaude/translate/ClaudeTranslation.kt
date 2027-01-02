package io.github.serifdrms.heyclaude.translate

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.ClaudeLauncher
import java.util.Locale

/**
 * Has a text translated in the Claude app. Claude gets it as a message that is ready to send, and has
 * no way to hand an answer to another app, so the user sends it and copies the answer. Pressing those
 * buttons for them would mean reading their screen, and Claude's terms don't allow it either.
 */
object ClaudeTranslation {

    /** Languages to translate into, beside those of this app. Claude knows many more. */
    val MoreLanguages = listOf(
        "ar", "ru", "uk", "pl", "ro", "nl", "sq", "el", "tr", "cs", "hu", "sr", "hr", "bg", "sv", "da", "no", "fi",
        "ca", "ja", "ko", "hi", "bn", "ur", "fa", "he", "vi", "th", "id",
    )

    /** Longer ones than this may be cut off in a link. */
    private const val LONGEST_LINK = 2_000

    /** Opens Claude with the request to translate [text]. Call it while the app is on screen. */
    fun ask(context: Context, text: String, from: String, to: String): Boolean {
        // With the country, as in Brazilian Portuguese, and in the language of the request.
        val reader = context.resources.configuration.locales[0]
        val (source, target) = listOf(from, to).map { Locale.forLanguageTag(it).getDisplayName(reader) }
        val request = context.getString(R.string.translation_request, source, target, text)
        val link = Intent(Intent.ACTION_VIEW, Uri.parse("claude://claude.ai/new?q=" + Uri.encode(request)))
        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, request)
        val ways = if (link.dataString.orEmpty().length <= LONGEST_LINK) listOf(link, share) else listOf(share, link)
        return ways.any { open(context, it) }
    }

    private fun open(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.setPackage(ClaudeLauncher.PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false // Not logged any further: the message would contain the text.
    } catch (_: SecurityException) {
        false
    }

    /** What was copied after [since], in the time of the clock, or null. Android only answers a window in front. */
    fun copied(context: Context, since: Long): String? {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        // Whatever was there before is none of the app's business.
        if ((clipboard.primaryClipDescription?.timestamp ?: 0L) < since) return null
        return clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.trim()?.ifEmpty { null }
    }
}
