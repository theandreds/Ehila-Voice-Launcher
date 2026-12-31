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
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.service.ListenTile
import io.github.serifdrms.heyclaude.service.ListenerService
import io.github.serifdrms.heyclaude.service.ListenerState
import io.github.serifdrms.heyclaude.service.Notifications
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Quick Settings tile and the permanent notification. */
@Composable
internal fun ShadePanel(settings: AppSettings) {
    val context = LocalContext.current

    // What the user really sees, not just what was asked for.
    fun isShown() = !Notifications.isBlocked(context, Notifications.listeningChannel(settings))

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
            context.getString(R.string.app_name),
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
        mutableStateOf(isShown())
    }
    LifecycleResumeEffect(Unit) {
        shown = isShown()
        onPauseOrDispose { }
    }

    fun show(wanted: Boolean) {
        settings.showNotification = wanted
        ListenerService.updateNotification(context)
        shown = isShown()
        if (shown == wanted) return
        // Only the user can block or unblock a channel; needed once.
        Toast.makeText(
            context,
            if (wanted) R.string.notification_unblock else R.string.notification_block,
            Toast.LENGTH_LONG,
        ).show()
        context.startActivity(
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, Notifications.listeningChannel(settings)),
        )
    }

    Panel {
        Box(Modifier.findable(Option.TILE)) {
            ToggleRow(
                stringResource(R.string.tile_title), stringResource(R.string.tile_desc), tileAdded, R.drawable.ic_tiles,
            ) { showTile(it) }
        }
        TilePreview(active = tileAdded && status.isActive, inPanel = tileAdded)
        Hairline()
        Box(Modifier.findable(Option.NOTIFICATION)) {
            ToggleRow(
                stringResource(R.string.notification_toggle),
                stringResource(R.string.notification_toggle_desc),
                shown,
                R.drawable.ic_bell,
            ) { show(it) }
        }
    }
}
