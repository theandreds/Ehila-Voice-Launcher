package io.github.serifdrms.heyclaude.service

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Intent
import android.os.Looper
import io.github.serifdrms.heyclaude.settings.AppSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class CarWatchTest {

    private val context = RuntimeEnvironment.getApplication()
    private val settings = AppSettings(context)
    private val adapter = context.getSystemService(BluetoothManager::class.java).adapter
    private val driving get() = ListenerState.driving.value
    private val changes = mutableListOf<Boolean>()
    private lateinit var watch: CarWatch

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        settings.chooseCar(CAR, "Car")
        watch = CarWatch(context, settings) { changes += it }
    }

    @After
    fun tearDown() = watch.stop()

    private fun report(state: Int, address: String = CAR) {
        context.sendBroadcast(
            Intent(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                .putExtra(BluetoothProfile.EXTRA_STATE, state)
                .putExtra(BluetoothDevice.EXTRA_DEVICE, adapter.getRemoteDevice(address)),
        )
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun followsTheChosenCar() {
        report(BluetoothProfile.STATE_CONNECTED, OTHER)
        assertFalse(driving)
        report(BluetoothProfile.STATE_CONNECTED)
        assertTrue(driving)
        report(BluetoothProfile.STATE_DISCONNECTED, OTHER)
        assertTrue(driving)
        report(BluetoothProfile.STATE_DISCONNECTED)
        assertFalse(driving)
        assertEquals(listOf(true, false), changes)
    }

    @Test
    fun staysOffForThisDriveOnceSwitchedOff() {
        report(BluetoothProfile.STATE_CONNECTED)
        watch.skip()
        assertFalse(driving)
        report(BluetoothProfile.STATE_CONNECTED)
        assertFalse(driving)
        report(BluetoothProfile.STATE_DISCONNECTED)
        report(BluetoothProfile.STATE_CONNECTED)
        assertTrue(driving)
    }

    @Test
    fun doesNothingWhileItIsSwitchedOff() {
        settings.carAuto = false
        report(BluetoothProfile.STATE_CONNECTED)
        assertFalse(driving)
        assertTrue(changes.isEmpty())
    }

    private companion object {
        const val CAR = "00:11:22:33:AA:BB"
        const val OTHER = "00:11:22:33:AA:CC"
    }
}
