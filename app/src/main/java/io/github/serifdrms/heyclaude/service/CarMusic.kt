package io.github.serifdrms.heyclaude.service

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.core.content.IntentCompat
import io.github.serifdrms.heyclaude.isGranted
import io.github.serifdrms.heyclaude.launch.LaunchResult
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.launch.VoiceCommands
import io.github.serifdrms.heyclaude.settings.AppSettings
import kotlin.concurrent.thread

/** A device the phone is paired with. */
data class PairedDevice(val address: String, val name: String)

/**
 * Opens Spotify and starts the music when the phone connects to the car the user picked. Needs
 * neither the listening service nor Shizuku: Android starts the app for it.
 */
object CarMusic {

    private const val TAG = "CarMusic"
    private const val CAR_SOUND_MS = 6_000L
    private const val CAR_SOUND_CHECK_MS = 200L

    /** Before Android 12 no permission had to be asked for. */
    fun maySeeDevices(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.isGranted(Manifest.permission.BLUETOOTH_CONNECT)

    /** What the phone is paired with, cars first. Empty while Bluetooth is off. */
    @SuppressLint("MissingPermission") // Asked for in maySeeDevices, which lint doesn't see through.
    fun pairedDevices(context: Context): List<PairedDevice> {
        if (!maySeeDevices(context)) return emptyList()
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return adapter.bondedDevices.orEmpty()
            // These can't play music the way a car does. Earbuds are often in the list a second time as one.
            .filter { it.type != BluetoothDevice.DEVICE_TYPE_LE }
            .sortedWith(compareBy({ rank(it.bluetoothClass) }, { it.name.orEmpty().lowercase() }))
            .map { PairedDevice(it.address, it.name ?: it.address) }
    }

    /** Not every car says that it is one, so the others are only listed further down. */
    private fun rank(kind: BluetoothClass?): Int = when {
        kind?.deviceClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO -> 0
        kind?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO -> 1
        else -> 2
    }

    /** Whether [intent] says that the chosen car can play the phone's sound from now on. */
    fun isCarReady(context: Context, intent: Intent): Boolean {
        val (address, state) = connection(intent) ?: return false
        val settings = AppSettings(context)
        return settings.carMusic && state == BluetoothProfile.STATE_CONNECTED && address == settings.carAddress
    }

    /** The address of the device [intent] is about and its new state, or null if it is about something else. */
    fun connection(intent: Intent): Pair<String, Int>? {
        if (intent.action != BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED) return null
        val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        return device?.let { it.address to intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) }
    }

    /** Takes several seconds, so call it off the main thread. Null if this isn't the moment for music. */
    fun start(context: Context): LaunchResult? {
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio.mode != AudioManager.MODE_NORMAL) return null // A call is ringing or going on.
        if (!waitForCarSound(audio)) return null
        return VoiceCommands.launch(context, VoiceCommand.MUSIC, mode = VoiceCommands.MUSIC_PLAY)
    }

    /** Without this the first seconds could come out of the phone. */
    private fun waitForCarSound(audio: AudioManager): Boolean {
        repeat((CAR_SOUND_MS / CAR_SOUND_CHECK_MS).toInt()) {
            val outputs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            if (outputs.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }) return true
            Thread.sleep(CAR_SOUND_CHECK_MS)
        }
        Log.w(TAG, "The car connected, but takes no sound")
        return false
    }
}

/** Android tells this receiver about every Bluetooth device that plays sound, as it connects and disconnects. */
class CarReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!CarMusic.isCarReady(context, intent)) return
        val pending = goAsync()
        val app = context.applicationContext
        thread {
            try {
                Log.i("CarMusic", "Connected to the car: ${CarMusic.start(app)}")
            } finally {
                pending.finish()
            }
        }
    }
}
