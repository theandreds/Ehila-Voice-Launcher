package io.github.serifdrms.heyclaude.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.settings.SettingsBackup
import io.github.serifdrms.heyclaude.ui.theme.LookChoice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saves everything to a file, for example in Google Drive, and brings it back on another phone. */
@Composable
internal fun BackupPanel(onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<Int?>(null) }

    fun run(uri: Uri?, done: Int, failed: Int, work: (Context, Uri) -> Unit, after: () -> Unit) {
        if (uri == null) return
        scope.launch {
            message = try {
                withContext(Dispatchers.IO) { work(context.applicationContext, uri) }
                after()
                done
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("BackupPanel", "Backup or restore failed", e)
                failed
            }
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        run(uri, R.string.backup_saved, R.string.backup_save_failed, SettingsBackup::write) { }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        run(uri, R.string.backup_restored, R.string.backup_restore_failed, SettingsBackup::read) {
            LookChoice.reload(context)
            onRestored()
        }
    }

    /** Hands the file to an app such as Drive, which does the upload itself. */
    fun saveOnline() {
        scope.launch {
            message = try {
                val uri = withContext(Dispatchers.IO) { SettingsBackup.shareable(context.applicationContext) }
                val send = Intent(Intent.ACTION_SEND)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                send.clipData = ClipData.newRawUri(null, uri)
                context.startActivity(Intent.createChooser(send, context.getString(R.string.backup_online)))
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("BackupPanel", "Sharing the backup failed", e)
                R.string.backup_save_failed
            }
        }
    }

    Panel {
        Explanation(stringResource(R.string.backup_title), stringResource(R.string.backup_desc))
        Entry {
            ActionRow(
                R.drawable.ic_phone,
                stringResource(R.string.backup_local),
                stringResource(R.string.backup_local_desc),
                onClick = { save.launch(SettingsBackup.FILE_NAME) },
            )
        }
        Entry {
            ActionRow(
                R.drawable.ic_cloud,
                stringResource(R.string.backup_online),
                stringResource(R.string.backup_online_desc),
                onClick = { saveOnline() },
            )
        }
        Entry {
            // Drive doesn't always report JSON as such, so let any file through and check it ourselves.
            ActionRow(
                R.drawable.ic_restore,
                stringResource(R.string.backup_restore),
                stringResource(R.string.backup_restore_desc),
                onClick = { open.launch(arrayOf("*/*")) },
            )
        }
        message?.let {
            Text(
                stringResource(it),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}
