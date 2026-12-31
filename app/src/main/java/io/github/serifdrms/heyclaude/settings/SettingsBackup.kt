package io.github.serifdrms.heyclaude.settings

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import io.github.serifdrms.heyclaude.wakeword.PersonalModel
import io.github.serifdrms.heyclaude.wakeword.PersonalStore
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject

/**
 * Saves settings and trained phrases to a file the user picks, for example in Google Drive, and
 * reads them back on another phone. Android's file picker does the transfer, so the app itself
 * still has no internet access.
 */
object SettingsBackup {

    const val FILE_NAME = "Ehila.json"
    private const val KIND = "ehila-backup"
    private const val OLD_KIND = "hey-claude-backup" // From before the app was renamed.
    private const val VERSION = 1
    private const val MAX_BYTES = 8 * 1024 * 1024

    /** Writes the backup to a private file that one other app, chosen by the user, may read. */
    fun shareable(context: Context): Uri {
        val folder = File(context.cacheDir, "backup").apply { mkdirs() }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", File(folder, FILE_NAME))
        write(context, uri)
        return uri
    }

    fun write(context: Context, target: Uri) {
        val phrases = JSONArray()
        val store = PersonalStore(context)
        for (item in store.list()) {
            val bytes = store.readBytes(item.id) ?: continue
            phrases.put(JSONObject().put("id", item.id).put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)))
        }
        val json = JSONObject()
            .put("kind", KIND)
            .put("version", VERSION)
            .put("settings", AppSettings(context).toJson())
            .put("phrases", phrases)
        val out = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("Can't write the file")
        out.use { it.write(json.toString(2).toByteArray()) }
    }

    /** Checks the whole file before changing anything, so a damaged one leaves the app as it was. */
    fun read(context: Context, source: Uri) {
        val input = context.contentResolver.openInputStream(source) ?: throw IOException("Can't read the file")
        val bytes = input.use { stream ->
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            while (true) {
                val n = stream.read(chunk)
                if (n < 0) break
                buffer.write(chunk, 0, n)
                if (buffer.size() > MAX_BYTES) throw IOException("File too large")
            }
            buffer.toByteArray()
        }
        val json = JSONObject(String(bytes))
        require(json.getString("kind") in setOf(KIND, OLD_KIND) && json.getInt("version") <= VERSION) { "Not a backup of this app" }

        val list = json.getJSONArray("phrases")
        val phrases = (0 until list.length()).map { i ->
            val item = list.getJSONObject(i)
            val id = item.getString("id")
            require(PersonalStore.isValidId(id)) { "Unexpected phrase id" }
            val data = Base64.decode(item.getString("data"), Base64.DEFAULT)
            DataInputStream(ByteArrayInputStream(data)).use(PersonalModel::read) // Throws if damaged.
            id to data
        }
        val settings = json.getJSONObject("settings")

        val store = PersonalStore(context)
        phrases.forEach { (id, data) -> store.writeBytes(id, data) }
        AppSettings(context).fromJson(settings)
    }
}
