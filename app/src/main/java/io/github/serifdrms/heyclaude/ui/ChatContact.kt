package io.github.serifdrms.heyclaude.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.WhatsApp
import io.github.serifdrms.heyclaude.settings.Chat

/**
 * Returns what a button calls to choose a person among the phone's contacts. Android's own list
 * does that and hands over this one number, so the app needs no permission to read the contacts.
 */
@Composable
internal fun rememberContactChoice(onPick: (Chat) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val picked = result.data?.data?.takeIf { result.resultCode == Activity.RESULT_OK } ?: return@rememberLauncherForActivityResult
        val chat = runCatching { read(context, picked) }.getOrNull()
        if (chat != null) onPick(chat) else Toast.makeText(context, R.string.chat_bad_number, Toast.LENGTH_LONG).show()
    }
    return {
        runCatching { launcher.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) }
            .onFailure { Toast.makeText(context, R.string.chat_no_contacts, Toast.LENGTH_LONG).show() }
    }
}

/** Null if the number has no country code and the phone can't tell which one it needs. */
private fun read(context: Context, contact: Uri): Chat? {
    val columns = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.NORMALIZED_NUMBER)
    return context.contentResolver.query(contact, columns, null, null, null)?.use { row ->
        if (!row.moveToFirst()) return null
        val written = row.getString(1).orEmpty()
        val number = WhatsApp.number(written)
            ?: WhatsApp.number(row.getString(2))
            ?: country(context)?.let { WhatsApp.number(PhoneNumberUtils.formatNumberToE164(written, it)) }
            ?: return null
        Chat(row.getString(0)?.trim().orEmpty().ifEmpty { written }, number)
    }
}

private fun country(context: Context): String? {
    val phone = context.getSystemService(TelephonyManager::class.java)
    return listOf(phone?.simCountryIso, phone?.networkCountryIso, context.resources.configuration.locales[0].country)
        .firstOrNull { !it.isNullOrEmpty() }?.uppercase()
}
