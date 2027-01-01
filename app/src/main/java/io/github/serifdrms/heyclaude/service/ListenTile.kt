package io.github.serifdrms.heyclaude.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import androidx.core.content.edit
import io.github.serifdrms.heyclaude.MainActivity
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.mayRecord
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Quick Settings tile that switches listening on and off. */
class ListenTile : TileService() {

    private val scope: CoroutineScope = MainScope()
    private var updates: Job? = null
    private var starting = false

    override fun onTileAdded() {
        super.onTileAdded()
        setAdded(this, true)
    }

    override fun onTileRemoved() {
        setAdded(this, false)
        super.onTileRemoved()
    }

    override fun onStartListening() {
        super.onStartListening()
        setAdded(this, true) // Only happens for a tile that is in the panel.
        updates?.cancel()
        updates = scope.launch { ListenerState.status.collect { show(it) } }
    }

    override fun onStopListening() {
        updates?.cancel()
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        if (ListenerState.status.value.isActive) {
            ListenerService.stopByUser(this)
            return
        }
        if (starting) return
        if (!mayRecord) {
            openApp()
            return
        }
        AppSettings(this).listeningWanted = true
        starting = true
        scope.launch {
            // Android doesn't let a tile open the microphone by itself. Shizuku can start the
            // service in the background; without it the app has to come up for a moment.
            val asked = withContext(Dispatchers.IO) { ShizukuBridge.startListening() }
            val running = asked && withTimeoutOrNull(START_WAIT_MS) {
                ListenerState.status.first { it.isActive }
            } != null
            starting = false
            if (!running) openApp()
        }
    }

    private fun show(status: ListenerStatus) {
        val tile = qsTile ?: return
        val on = status.isActive
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        // Set here as well as in the manifest, because phones keep an old manifest icon after an update.
        tile.icon = Icon.createWithResource(this, R.drawable.ic_logo)
        tile.label = getString(R.string.app_name)
        val pause = status as? ListenerStatus.Paused
        tile.subtitle = getString(
            when {
                pause != null -> R.string.status_paused
                on -> R.string.tile_on
                else -> R.string.tile_off
            },
        )
        // There is no room to show the reason, but a screen reader says it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = pause?.let { getString(R.string.status_paused) + ". " + getString(it.reason) }
        }
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun openApp() {
        val intent = MainActivity.resumeIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 3, intent, Notifications.PENDING_FLAGS))
            } else {
                startActivityAndCollapse(intent)
            }
        } catch (e: RuntimeException) {
            Log.w("ListenTile", "Could not open the app", e)
        }
    }

    companion object {
        private const val START_WAIT_MS = 3_000L

        private const val PREFS = "device" // Kept apart: it says nothing about another phone.
        private const val KEY_ADDED = "tile_added"
        private var added: MutableStateFlow<Boolean>? = null

        /** Whether the tile is in the Quick Settings panel, as far as Android has told us. */
        fun isAdded(context: Context): StateFlow<Boolean> = addedFlow(context)

        fun setAdded(context: Context, value: Boolean) {
            addedFlow(context).value = value
            prefs(context).edit { putBoolean(KEY_ADDED, value) }
        }

        private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        @Synchronized
        private fun addedFlow(context: Context): MutableStateFlow<Boolean> =
            added ?: MutableStateFlow(prefs(context).getBoolean(KEY_ADDED, false)).also { added = it }

        fun component(context: Context) = ComponentName(context, ListenTile::class.java)

        /** Redraws the tile after a change made elsewhere. */
        fun refresh(context: Context) {
            runCatching { requestListeningState(context, component(context)) }
        }
    }
}
