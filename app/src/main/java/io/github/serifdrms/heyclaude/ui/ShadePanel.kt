package io.github.serifdrms.heyclaude.ui

import android.app.StatusBarManager
import android.content.Intent
import android.graphics.drawable.Icon as SystemIcon
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.service.ListenTile
import io.github.serifdrms.heyclaude.service.ListenerState
import io.github.serifdrms.heyclaude.service.Notifications
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Quick Settings tile and the permanent notification. */
@Composable
internal fun ShadePanel() {
    val context = LocalContext.current
    val resources = LocalResources.current

    val status by ListenerState.status.collectAsStateWithLifecycle()
    val tileAdded by remember { ListenTile.isAdded(context) }.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()

    fun askForTile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(context, R.string.tile_add_by_hand, Toast.LENGTH_LONG).show()
            return
        }
        context.getSystemService(StatusBarManager::class.java).requestAddTileService(
            ListenTile.component(context),
            resources.getString(R.string.app_name),
            SystemIcon.createWithResource(context, R.drawable.ic_logo),
            context.mainExecutor,
        ) { result ->
            if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
            ) {
                ListenTile.setAdded(context, true)
            }
        }
    }

    // Shizuku can do both directly. Without it Android offers a dialog to add, and nothing to remove.
    fun showTile(wanted: Boolean) {
        scope.launch {
            val done = withContext(Dispatchers.IO) { ShizukuBridge.setTileShown(wanted) }
            when {
                done -> ListenTile.setAdded(context, wanted)
                wanted -> askForTile()
                else -> Toast.makeText(context, R.string.tile_remove_by_hand, Toast.LENGTH_LONG).show()
            }
        }
    }

    var shown by remember {
        Notifications.createChannels(context)
        mutableStateOf(Notifications.isListeningShown(context))
    }
    LifecycleResumeEffect(Unit) {
        shown = Notifications.isListeningShown(context)
        onPauseOrDispose { }
    }

    // Only the user can switch it off, so this leads there. The switch shows how it really is.
    fun openSettings() = context.startActivity(
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, Notifications.LISTENING_CHANNEL),
    )

    Panel {
        Entry {
            Box(Modifier.findable(Option.TILE)) {
                ToggleRow(
                    stringResource(R.string.tile_title), stringResource(R.string.tile_desc), tileAdded, R.drawable.ic_tiles,
                ) { showTile(it) }
            }
            TilePreview(active = tileAdded && status.isActive, inPanel = tileAdded)
        }
        Entry {
            Box(Modifier.findable(Option.NOTIFICATION)) {
                ToggleRow(
                    stringResource(R.string.notification_toggle),
                    stringResource(R.string.notification_toggle_desc),
                    shown,
                    R.drawable.ic_bell,
                ) { openSettings() }
            }
        }
    }
}
