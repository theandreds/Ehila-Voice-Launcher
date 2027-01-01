package io.github.serifdrms.heyclaude.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import io.github.serifdrms.heyclaude.isInstalled
import io.github.serifdrms.heyclaude.launch.HomeCommand
import io.github.serifdrms.heyclaude.launch.TripTracker
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge
import java.util.concurrent.Executors

/**
 * Switches the car mode on while Google Maps navigates by car, and off again afterwards. Needs Shizuku.
 *
 * Android doesn't announce navigation, so this looks every now and then, and at once when a spoken
 * direction is heard to begin. A trip is started with the screen on, so with the screen off it only
 * looks while one is under way.
 */
internal class MapsWatch(
    private val context: Context,
    private val settings: AppSettings,
    private val onChange: () -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val power = context.getSystemService(PowerManager::class.java)
    private var tracker = TripTracker()
    private var looking = false
    private var stopped = false
    private val next = Runnable { look() }

    // Android tells every app what kind of sound is playing, but not whose it is or what it says.
    private val audio = context.getSystemService(AudioManager::class.java)
    private val guidance = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
            if (tracker.driving || tracker.unsure) return
            if (configs.any { it.audioAttributes.usage == AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE }) look()
        }
    }

    init {
        audio.registerAudioPlaybackCallback(guidance, main)
    }

    /** Looks now, and from then on by itself for as long as that makes sense. */
    fun look() {
        main.removeCallbacks(next)
        if (stopped || looking) return
        if (!settings.carAuto || !context.isInstalled(HomeCommand.MAPS_PACKAGE)) {
            tracker = TripTracker()
            publish()
            return
        }
        if (!power.isInteractive && !tracker.driving) return
        looking = true
        worker.execute {
            val trip = ShizukuBridge.mapsTrip()
            main.post {
                looking = false
                if (stopped) return@post
                tracker.read(trip)
                publish()
                main.postDelayed(next, interval())
            }
        }
    }

    private fun interval(): Long = when {
        tracker.unsure -> CONFIRM_MS
        tracker.driving -> UNDERWAY_MS
        else -> WAITING_MS
    }

    /** Leaves the car mode off until the next trip. */
    fun skip() {
        tracker.skip()
        publish()
    }

    fun stop() {
        stopped = true
        main.removeCallbacks(next)
        audio.unregisterAudioPlaybackCallback(guidance)
        worker.shutdown()
        ListenerState.setDriving(false)
        Notifications.hideCar(context)
    }

    private fun publish() {
        if (tracker.driving == ListenerState.driving.value) return
        ListenerState.setDriving(tracker.driving)
        if (tracker.driving) Notifications.showCar(context) else Notifications.hideCar(context)
        onChange()
    }

    private companion object {
        /** Short, because the user is waiting for the car mode, and the screen is on anyway. */
        const val WAITING_MS = 10_000L

        /** Nobody waits for the end of a trip, and the screen may be off. */
        const val UNDERWAY_MS = 30_000L
        const val CONFIRM_MS = 2_000L
    }
}
