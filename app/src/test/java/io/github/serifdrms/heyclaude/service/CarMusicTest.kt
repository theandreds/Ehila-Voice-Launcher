package io.github.serifdrms.heyclaude.service

import android.app.Application
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import io.github.serifdrms.heyclaude.launch.LaunchResult
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.AudioDeviceInfoBuilder
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class CarMusicTest {

    private val context = RuntimeEnvironment.getApplication()
    private val settings = AppSettings(context)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val adapter = context.getSystemService(BluetoothManager::class.java).adapter
    private val player = VoiceCommand.MUSIC.app!!

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(android.Manifest.permission.BLUETOOTH_CONNECT)
        settings.chooseCar(CAR, "Car")
        settings.carMusic = true
        ShadowSettings.setCanDrawOverlays(true)
    }

    private fun event(address: String = CAR, state: Int = BluetoothProfile.STATE_CONNECTED, action: String = CONNECTION) =
        Intent(action)
            .putExtra(BluetoothProfile.EXTRA_STATE, state)
            .putExtra(BluetoothDevice.EXTRA_DEVICE, adapter.getRemoteDevice(address))

    private fun installSpotify() {
        val name = ComponentName(player, "$player.Main")
        shadowOf(context.packageManager).apply {
            addActivityIfNotPresent(name)
            addIntentFilterForActivity(name, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
    }

    private fun connectSound() {
        val car = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build()
        shadowOf(audio).setOutputDevices(listOf(car))
    }

    @Test
    fun onlyTheChosenCarCounts() {
        assertTrue(CarMusic.isCarReady(context, event()))
        assertFalse(CarMusic.isCarReady(context, event(address = HEADPHONES)))
        assertFalse(CarMusic.isCarReady(context, event(state = BluetoothProfile.STATE_DISCONNECTED)))
        assertFalse(CarMusic.isCarReady(context, event(state = BluetoothProfile.STATE_CONNECTING)))
        assertFalse(CarMusic.isCarReady(context, event(action = "something.else")))
        assertFalse(CarMusic.isCarReady(context, Intent(CONNECTION)))
        settings.carMusic = false
        assertFalse(CarMusic.isCarReady(context, event()))
    }

    @Test
    fun opensSpotifyAndPressesPlay() {
        installSpotify()
        connectSound()
        // The voice command's own choice, "just open", doesn't matter here.
        settings.setCommandMode(VoiceCommand.MUSIC, 1)
        assertEquals(LaunchResult.COMMAND_DONE, CarMusic.start(context))
        assertEquals(player, shadowOf(context).nextStartedActivity.component?.packageName)
        val keys = shadowOf(context).broadcastIntents.filter { it.action == Intent.ACTION_MEDIA_BUTTON }
        assertEquals(listOf(player, player), keys.map { it.`package` })
    }

    @Test
    fun staysQuietDuringACallAndWithoutTheCarsSound() {
        installSpotify()
        assertNull(CarMusic.start(context)) // Nothing but the phone to play on.
        connectSound()
        audio.mode = AudioManager.MODE_IN_CALL
        assertNull(CarMusic.start(context))
        assertNull(shadowOf(context).nextStartedActivity)
    }

    @Test
    fun listsCarsFirstAndOnlyWhatPlaysMusic() {
        fun device(
            address: String,
            name: String,
            kind: Int,
            type: Int = BluetoothDevice.DEVICE_TYPE_CLASSIC,
        ): BluetoothDevice = adapter.getRemoteDevice(address).also {
            shadowOf(it).setType(type)
            shadowOf(it).setName(name)
            shadowOf(it).setBluetoothClass(
                BluetoothClass::class.java.getDeclaredConstructor(Int::class.javaPrimitiveType)
                    .apply { isAccessible = true }.newInstance(kind),
            )
        }
        shadowOf(adapter).setBondedDevices(
            setOf(
                device("00:00:00:00:00:01", "A watch", BluetoothClass.Device.WEARABLE_WRIST_WATCH),
                device(HEADPHONES, "Headphones", BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES),
                device("00:00:00:00:00:02", "Headphones", 0, BluetoothDevice.DEVICE_TYPE_LE),
                device(CAR, "My car", BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO),
            ),
        )
        assertEquals(listOf("My car", "Headphones", "A watch"), CarMusic.pairedDevices(context).map { it.name })
    }

    private companion object {
        const val CAR = "00:11:22:33:AA:BB"
        const val HEADPHONES = "00:11:22:33:AA:CC"
        const val CONNECTION = BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED
    }
}
