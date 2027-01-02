package io.github.serifdrms.heyclaude.launch

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.serifdrms.heyclaude.isInstalled
import java.net.URLEncoder

/** Opens the chat with one person, with a text in the field. Sending it is left to the user. */
object WhatsApp {

    const val PACKAGE = "com.whatsapp"
    private val Packages = listOf(PACKAGE, "com.whatsapp.w4b")
    private val Lengths = 7..15 // The longest number there is has 15 digits.

    fun isIt(packageName: String): Boolean = packageName in Packages

    /** WhatsApp, or WhatsApp Business where that is the only one. */
    fun installed(context: Context): String? = Packages.firstOrNull(context::isInstalled)

    /** The bare digits of an international number, as WhatsApp wants it, or null if the country code is missing. */
    fun number(written: String?): String? {
        val dialled = written.orEmpty().filter { it == '+' || it in '0'..'9' }
        val digits = when {
            dialled.startsWith("+") -> dialled.drop(1)
            dialled.startsWith("00") -> dialled.drop(2)
            else -> return null
        }
        return digits.takeIf { it.length in Lengths && it.all(Char::isDigit) && it[0] != '0' }
    }

    /** WhatsApp's own "click to chat". The person doesn't have to be among its contacts. */
    fun link(number: String, text: String): String {
        val message = text.trim()
        val query = if (message.isEmpty()) "" else "?text=" + URLEncoder.encode(message, "UTF-8").replace("+", "%20")
        return "https://wa.me/$number$query"
    }

    /** Goes straight to [packageName], never to a browser. Call it while the app is on screen. */
    fun openChat(context: Context, packageName: String, number: String, text: String): Boolean = try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(link(number, text)))
                .setPackage(packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    } catch (_: ActivityNotFoundException) {
        false // Not logged any further: the message would contain the link.
    } catch (_: SecurityException) {
        false
    }
}
