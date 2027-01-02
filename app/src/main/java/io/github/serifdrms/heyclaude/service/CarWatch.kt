package io.github.serifdrms.heyclaude.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import io.github.serifdrms.heyclaude.settings.AppSettings

/**
 * Switches the car mode on while the phone is connected to the Bluetooth of the car the user picked.
 * Android reports every change, so nothing runs in between.
 */
internal class CarWatch(
    private val context: Context,
    private val settings: AppSettings,
    private val onChange: (driving: Boolean) -> Unit,
) {
    private var connected = false
    private var skipped = false
    private var stopped = false

    /** Android's list of connected devices, for a car that was there before the app began to listen. */
    private var sound: BluetoothProfile? = null
    private var asked = false
    private val soundListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (stopped) return close(proxy)
            sound = proxy
            look()
        }

        /** Bluetooth was switched off. */
        override fun onServiceDisconnected(profile: Int) {
            sound = null
            set(false)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val (address, state) = CarMusic.connection(intent) ?: return
            if (address != settings.carAddress) return
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> set(true)
                BluetoothProfile.STATE_DISCONNECTED -> set(false)
            }
        }
    }

    init {
        // Exported because Android's Bluetooth runs as an app of its own. Only the system can send this.
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED,
        )
    }

    /** Looks whether the car is there now, for example after another one was picked. */
    @SuppressLint("MissingPermission") // Asked for in maySeeDevices, which lint doesn't see through.
    fun look() {
        if (stopped) return
        if (settings.carAddress == null || !CarMusic.maySeeDevices(context)) return set(false)
        val proxy = sound
        if (proxy != null) {
            set(proxy.connectedDevices.any { it.address == settings.carAddress })
        } else if (!asked) {
            // Once is enough: the answer also comes again whenever Bluetooth is switched on.
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            asked = adapter?.getProfileProxy(context, soundListener, BluetoothProfile.A2DP) == true
        }
    }

    /** Leaves the car mode off until the next time the car connects. */
    fun skip() {
        skipped = connected
        publish()
    }

    fun stop() {
        stopped = true
        context.unregisterReceiver(receiver)
        sound?.let(::close)
        sound = null
        ListenerState.setDriving(false)
    }

    private fun close(proxy: BluetoothProfile) {
        context.getSystemService(BluetoothManager::class.java)?.adapter?.closeProfileProxy(BluetoothProfile.A2DP, proxy)
    }

    private fun set(value: Boolean) {
        connected = value
        if (!value) skipped = false
        publish()
    }

    private fun publish() {
        val driving = connected && !skipped && settings.carAuto
        if (driving == ListenerState.driving.value) return
        ListenerState.setDriving(driving)
        onChange(driving)
    }
}
