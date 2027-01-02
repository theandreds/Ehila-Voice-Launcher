// Modified by andreds; see CHANGELOG.md.
package io.github.serifdrms.heyclaude.service

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.widget.Toast
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.audio.MicCapture
import io.github.serifdrms.heyclaude.audio.SoundGate
import io.github.serifdrms.heyclaude.audio.loudness
import io.github.serifdrms.heyclaude.launch.ClaudeLauncher
import io.github.serifdrms.heyclaude.launch.LaunchMethod
import io.github.serifdrms.heyclaude.launch.LaunchResult
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.launch.VoiceCommands
import io.github.serifdrms.heyclaude.mayRecord
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.settings.GlowMode
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge
import io.github.serifdrms.heyclaude.wakeword.WakeWordDetector
import io.github.serifdrms.heyclaude.wakeword.WakeWordEngine
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.Executors

/**
 * Foreground service that listens for the wake word, by default also while the phone is locked.
 *
 * Android only lets a microphone foreground service start while the app is on screen, so it
 * is started from the Start button and then keeps running. The microphone itself is opened
 * and closed as the screen is unlocked and locked, unless listening while locked is on. It is
 * also closed outside the chosen hours and once the phone hasn't been used for a while, because
 * Android keeps the processor awake for as long as it is open; see [whyPaused].
 */
class ListenerService : Service() {

    private val main = Handler(Looper.getMainLooper())
    private lateinit var settings: AppSettings
    @Volatile private var engine: WakeWordEngine? = null
    private var mic: MicCapture? = null
    private val gate = SoundGate()
    private val glow by lazy { EdgeGlow(this) }
    private var receiverRegistered = false
    private var started = false
    private var destroyed = false
    private var announced = false
    private var inCooldown = false

    // Loading the models and calls to Shizuku block briefly, so they stay off the main thread.
    private val background = Executors.newSingleThreadExecutor()

    private lateinit var audio: AudioManager
    private lateinit var carWatch: CarWatch

    // Without this the CPU may sleep with the screen off and detection would stall.
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Ehila:listening")
            .apply { setReferenceCounted(false) }
    }

    // Claude keeps the microphone open while its voice mode is up. Listening at the same time
    // can leave Claude hearing silence, so we stay off until nobody else is recording.
    // Android only tells us that some recording exists, not whose it is or what it hears.
    private val recordingWatch = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
            onMicUsageChanged()
        }
    }
    private val resumeWhenMicFree = Runnable { resumeIfAllowed() }

    private val resumeAfterCooldown = Runnable {
        inCooldown = false
        resumeIfAllowed()
    }

    // Whether the phone has been unlocked since the screen was last switched off, and when it was
    // last used. Lighting up the locked screen, as a notification does, doesn't count.
    private var inUse = false
    private var lastUse = SystemClock.elapsedRealtime()

    // While listening the processor is awake, so this runs on time. The end of a pause needs an alarm.
    private val pauseWhenDue = Runnable { resumeIfAllowed() }

    // USER_PRESENT can arrive a moment before the keyguard reports itself unlocked, so a
    // single check right after the broadcast isn't enough. Poll briefly while the screen is on.
    private var unlockChecks = 0
    private val unlockWatch = object : Runnable {
        override fun run() {
            if (isUnlocked() || whyPaused() == null) {
                resumeIfAllowed()
                return
            }
            val screenOn = getSystemService(PowerManager::class.java).isInteractive
            if (screenOn && ++unlockChecks < UNLOCK_CHECK_LIMIT) {
                main.postDelayed(this, UNLOCK_CHECK_INTERVAL_MS)
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    main.removeCallbacks(unlockWatch)
                    glow.remove()
                    if (inUse) lastUse = SystemClock.elapsedRealtime()
                    inUse = false
                    if (settings.listenWhenLocked) resumeIfAllowed() else pause(ListenerStatus.PausedLocked)
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    if (intent.action == Intent.ACTION_USER_PRESENT) inUse = true
                    watchForUnlock()
                }
                // The clock was changed or the phone is in another time zone.
                else -> resumeIfAllowed()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        settings = AppSettings(this)
        carWatch = CarWatch(this, settings) { driving ->
            if (driving) Notifications.showCar(this) else Notifications.hideCar(this)
            onCarChanged()
        }
        settings.onSensitivityChanged {
            onCarChanged()
            if (started) carWatch.look()
        }
        settings.onPausesChanged { main.post(pauseWhenDue) }
        audio = getSystemService(AudioManager::class.java)
        audio.registerAudioRecordingCallback(recordingWatch, main)
        Notifications.createChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                settings.listeningWanted = false
                stopSelf()
            }
            ACTION_SKIP_CAR -> if (started) carWatch.skip() else stopSelf()
            // The UI is on screen, so the phone is certainly unlocked.
            ACTION_RECHECK -> if (started) watchForUnlock() else stopSelf()
            ACTION_HOURS_BEGIN -> if (started) resumeIfAllowed() else stopSelf()
            else -> start()
        }
        return START_NOT_STICKY
    }

    private fun start() {
        when {
            !mayRecord -> fail(ErrorReason.PERMISSION)
            !enterForeground() -> {
                ListenerState.setStatus(ListenerStatus.Stopped)
                stopSelf()
            }
            engine != null -> listen()
            !started -> {
                started = true
                ListenerState.setStatus(ListenerStatus.Starting)
                background.execute(::loadEngine)
            }
        }
    }

    /**
     * Runs on the background thread: reading the models takes long enough to make the screen
     * stutter. [onDestroy] closes the engine on the same thread, so never while it is loading.
     */
    private fun loadEngine() {
        try {
            engine = WakeWordEngine.load(this, settings.listeningThreshold(inCarMode()), settings.activePhrase, VoiceCommands.models(this))
            main.post { if (!destroyed) listen() }
        } catch (e: Exception) {
            Log.e(TAG, "Could not load models", e)
            main.post { if (!destroyed) fail(ErrorReason.MODELS, e) }
        }
    }

    /** Everything is loaded: opens the microphone, or waits until it may. */
    private fun listen() {
        val loaded = engine ?: return
        if (mic == null) mic = MicCapture(this, ::onChunk) { error -> main.post { fail(ErrorReason.MICROPHONE, error) } }
        ListenerState.setPhrases(loaded.phrases)
        applySensitivity(loaded.detector)
        settings.listeningWanted = true
        Notifications.hideReminder(this)
        enterForeground() // Again, because the phrase to show is known only now.
        background.execute { ShizukuBridge.prepare() }

        if (!announced) {
            announced = true
            // Not after a short pause, such as switching to another phrase.
            if (pausedByApp) pausedByApp = false else Notifications.announce(this, R.string.event_started)
            ListenTile.refresh(this)
        }

        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }

        resumeIfAllowed()
        carWatch.look()
    }

    private fun applySensitivity(detector: WakeWordDetector) {
        val inCar = inCarMode()
        detector.threshold = settings.listeningThreshold(inCar)
        detector.inCar = inCar
    }

    /** Switched on by hand, or by itself because the phone is connected to the car. */
    private fun inCarMode(): Boolean = settings.carMode || ListenerState.driving.value

    private fun onCarChanged() {
        engine?.detector?.let(::applySensitivity)
        resumeIfAllowed() // In the car no pause applies.
    }

    /** Gives up. If listening was on, [onDestroy] offers to start it again. */
    private fun fail(reason: ErrorReason, cause: Throwable? = null) {
        if (cause != null) Log.e(TAG, "Stopping: $reason", cause)
        wakeLock.release()
        ListenerState.setStatus(ListenerStatus.Error(reason))
        stopSelf()
    }

    override fun onDestroy() {
        destroyed = true
        main.removeCallbacksAndMessages(null)
        settings.onSensitivityChanged(null)
        settings.onPausesChanged(null)
        alarms.cancel(hoursBegin)
        carWatch.stop()
        Notifications.hideCar(this)
        audio.unregisterAudioRecordingCallback(recordingWatch)
        if (receiverRegistered) unregisterReceiver(screenReceiver)
        mic?.shutdown()
        mic = null
        wakeLock.release()
        glow.remove()
        background.execute {
            engine?.close()
            engine = null
        }
        background.shutdown()
        // Keep a startup error on screen; otherwise show that listening has stopped.
        if (ListenerState.status.value !is ListenerStatus.Error) ListenerState.setStatus(ListenerStatus.Stopped)
        when {
            pausedByApp -> Unit
            !settings.listeningWanted -> if (announced) Notifications.announce(this, R.string.event_stopped)
            else -> Notifications.showReminder(this) // Stopped without being asked to.
        }
        ListenTile.refresh(this)
        super.onDestroy()
    }

    /** Shows, or swaps, the notification Android requires while listening. */
    private fun enterForeground(): Boolean = try {
        ServiceCompat.startForeground(
            this,
            Notifications.LISTENING_ID,
            Notifications.listening(this, phrase(), ListenerState.status.value),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
        )
        true
    } catch (e: Exception) {
        // Thrown when the start didn't come from the foreground (e.g. a restart by the system).
        Log.w(TAG, "Could not enter the foreground", e)
        false
    }

    /** Runs on the capture thread. */
    private fun onChunk(chunk: ShortArray) {
        val detector = engine?.detector ?: return
        ListenerState.setLoudness(loudness(chunk))
        val pending = gate.pass(chunk)
        for (piece in pending) {
            val hit = detector.process(piece)
            val test = ListenerState.test
            if (test != null) {
                test.peak = maxOf(test.peak, detector.lastScore)
                if (hit != null && VoiceCommand.of(hit.wakeWordId) == null) test.recognised = true
            } else if (hit != null && !ListenerState.ignoresMatches) {
                main.post { onWakeWord(VoiceCommand.of(hit.wakeWordId)) }
                break
            }
        }
    }

    private fun onWakeWord(command: VoiceCommand?) {
        if (inCooldown || ListenerState.ignoresMatches) return
        Log.i(TAG, "Wake word detected")
        lastUse = SystemClock.elapsedRealtime()
        // Release the mic first so Claude can open it right away.
        startCooldown()
        if (settings.vibrate) vibrate()
        // Ahead of what opens next, on the same thread: Claude shouldn't hear the sound.
        if (Chime.isWanted(settings.soundMode, inCarMode(), audio.ringerMode)) background.execute(Chime::play)
        if (isUnlocked()) lightUp(command)
        val event = WakeEvent(System.currentTimeMillis(), result = null, command = command)
        ListenerState.setLastEvent(event)
        main.removeCallbacks(openAfterUnlock)
        if ((command != null || settings.launchMethod == LaunchMethod.ASSIST_KEY) && !isUnlocked()) {
            // Nothing can open over the lock screen, so ask for the unlock and open it then.
            background.execute {
                if (ShizukuBridge.askToUnlock()) main.post { waitForUnlock(event) } else open(event)
            }
        } else {
            background.execute { open(event) }
        }
    }

    private fun startCooldown() {
        pause(ListenerStatus.PausedCooldown)
        inCooldown = true
        main.removeCallbacks(resumeAfterCooldown)
        main.postDelayed(resumeAfterCooldown, settings.cooldownSeconds * 1000L)
    }

    /** Runs on the background thread. */
    private fun open(event: WakeEvent) {
        val result = event.command?.let { VoiceCommands.launch(this, it) }
            ?: ClaudeLauncher.launch(this, settings.launchMethod)
        if (result == LaunchResult.FAILED) Log.w(TAG, "Claude could not be opened")
        ListenerState.setLastEvent(event.copy(result = result))
        if (result == LaunchResult.COMMAND_ALREADY) {
            main.post { Toast.makeText(this, R.string.home_already, Toast.LENGTH_LONG).show() }
        }
    }

    private var pendingEvent: WakeEvent? = null
    private var unlockDeadline = 0L
    private val openAfterUnlock = object : Runnable {
        override fun run() {
            val event = pendingEvent ?: return
            if (isUnlocked()) {
                pendingEvent = null
                lightUp(event.command)
                // Listening may have resumed while waiting; Claude needs the microphone now.
                startCooldown()
                background.execute {
                    Thread.sleep(UNLOCK_SETTLE_MS)
                    open(event)
                }
            } else if (SystemClock.elapsedRealtime() < unlockDeadline) {
                main.postDelayed(this, UNLOCK_POLL_MS)
            } else {
                pendingEvent = null
                ListenerState.setLastEvent(event.copy(result = LaunchResult.NOT_UNLOCKED))
            }
        }
    }

    private fun waitForUnlock(event: WakeEvent) {
        if (engine == null) return // The service stopped in the meantime.
        pendingEvent = event
        unlockDeadline = SystemClock.elapsedRealtime() + UNLOCK_WAIT_MS
        ListenerState.setLastEvent(event.copy(result = LaunchResult.WAITING_FOR_UNLOCK))
        main.removeCallbacks(openAfterUnlock)
        main.post(openAfterUnlock)
    }

    /** Only Claude keeps listening afterwards; a command is done in a moment. */
    private fun lightUp(command: VoiceCommand?) {
        val mode = settings.glowMode
        if (mode != GlowMode.OFF) glow.show(follow = command == null && mode == GlowMode.LISTENING)
    }

    private fun vibrate() {
        getSystemService(Vibrator::class.java)
            ?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun pause(status: ListenerStatus) {
        mic?.stop()
        wakeLock.release()
        if (status == ListenerStatus.PausedLocked) {
            // Locking the screen cancels any cooldown; unlocking starts fresh.
            main.removeCallbacks(resumeAfterCooldown)
            inCooldown = false
        }
        show(status)
    }

    /** Tells the app and the notification. The short pause after a phrase isn't worth a change there. */
    private fun show(status: ListenerStatus) {
        ListenerState.setStatus(status)
        if (status != ListenerStatus.PausedCooldown) Notifications.updateListening(this, phrase(), status)
    }

    private fun phrase(): String? = engine?.phrases?.firstOrNull()

    private fun watchForUnlock() {
        unlockChecks = 0
        main.removeCallbacks(unlockWatch)
        main.post(unlockWatch)
    }

    private fun othersRecording(): Boolean {
        val own = mic?.sessionId ?: -1
        return audio.activeRecordingConfigurations.any { it.clientAudioSessionId != own }
    }

    private fun onMicUsageChanged() {
        val capture = mic ?: return
        val others = othersRecording()
        glow.onMicUsage(others)
        if (others) {
            main.removeCallbacks(resumeWhenMicFree)
            if (capture.isRunning) pause(ListenerStatus.PausedMicBusy)
        } else if (ListenerState.status.value == ListenerStatus.PausedMicBusy) {
            // Wait a little: voice apps often release the mic briefly between turns.
            main.removeCallbacks(resumeWhenMicFree)
            main.postDelayed(resumeWhenMicFree, MIC_FREE_DELAY_MS)
        }
    }

    private fun resumeIfAllowed() {
        if (isUnlocked()) inUse = true
        if (inCooldown) return
        val capture = mic ?: return
        main.removeCallbacks(pauseWhenDue)
        alarms.cancel(hoursBegin)
        val reason = whyPaused()
        if (reason != null) {
            if (ListenerState.status.value != reason) pause(reason)
            if (reason == ListenerStatus.PausedHours) wakeWhenHoursBegin()
            return
        }
        untilNextPause()?.let { main.postDelayed(pauseWhenDue, it.coerceAtLeast(MIN_RECHECK_MS)) }
        if (capture.isRunning) {
            updateWakeLock()
            return
        }
        if (othersRecording()) {
            show(ListenerStatus.PausedMicBusy)
            return
        }
        engine?.detector?.apply {
            applySensitivity(this)
            reset()
        }
        gate.reset()
        capture.start()
        if (capture.isRunning) {
            updateWakeLock()
            show(ListenerStatus.Listening)
        }
    }

    @SuppressLint("WakelockTimeout") // Released whenever the microphone is closed.
    private fun updateWakeLock() {
        if (settings.listenWhenLocked) wakeLock.acquire() else wakeLock.release()
    }

    /** Why the microphone has to stay closed now, or null if the app may listen. */
    private fun whyPaused(): ListenerStatus? = when {
        !settings.listenWhenLocked && !isUnlocked() -> ListenerStatus.PausedLocked
        ListenerState.dictating -> ListenerStatus.PausedMicBusy
        // Nobody touches the phone while driving, and a trial is asked for.
        inCarMode() || ListenerState.test != null -> null
        settings.listeningHours?.contains(LocalTime.now()) == false -> ListenerStatus.PausedHours
        untilIdle() == 0L -> ListenerStatus.PausedIdle
        else -> null
    }

    /** Milliseconds until the phone counts as unused, or null if it is in use or that doesn't matter. */
    private fun untilIdle(): Long? {
        if (!settings.idlePause || inUse) return null
        return (lastUse + settings.idleMinutes * 60_000L - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
    }

    /** Milliseconds until [whyPaused] has to be asked again, or null if nothing is planned. */
    private fun untilNextPause(): Long? {
        val now = ZonedDateTime.now()
        val hoursEnd = settings.listeningHours?.nextEnd(now)?.let { Duration.between(now, it).toMillis() }
        return listOfNotNull(untilIdle(), hoursEnd).minOrNull()
    }

    private val alarms by lazy { getSystemService(AlarmManager::class.java) }
    private val hoursBegin by lazy {
        PendingIntent.getService(this, 5, intent(this, ACTION_HOURS_BEGIN), Notifications.PENDING_FLAGS)
    }

    /** The processor may sleep until then. Android can be some minutes late, which does no harm. */
    private fun wakeWhenHoursBegin() {
        val start = settings.listeningHours?.nextStart(ZonedDateTime.now()) ?: return
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, start.toInstant().toEpochMilli(), hoursBegin)
    }

    private fun isUnlocked(): Boolean {
        val power = getSystemService(PowerManager::class.java)
        val keyguard = getSystemService(KeyguardManager::class.java)
        return power.isInteractive && !keyguard.isKeyguardLocked
    }

    companion object {
        private const val TAG = "ListenerService"

        /** Set while the app itself stops listening for a moment and will start it again. */
        @Volatile private var pausedByApp = false

        private const val ACTION_STOP = "io.github.serifdrms.heyclaude.action.STOP"
        private const val ACTION_SKIP_CAR = "io.github.serifdrms.heyclaude.action.SKIP_CAR"
        private const val ACTION_RECHECK = "io.github.serifdrms.heyclaude.action.RECHECK"
        private const val ACTION_HOURS_BEGIN = "io.github.serifdrms.heyclaude.action.HOURS_BEGIN"
        private const val MIN_RECHECK_MS = 1_000L
        private const val UNLOCK_CHECK_INTERVAL_MS = 500L
        private const val UNLOCK_CHECK_LIMIT = 120 // one minute of polling at most
        private const val UNLOCK_WAIT_MS = 20_000L
        private const val UNLOCK_POLL_MS = 200L
        private const val UNLOCK_SETTLE_MS = 400L
        private const val MIC_FREE_DELAY_MS = 4_000L

        private fun intent(context: Context, action: String? = null) =
            Intent(context, ListenerService::class.java).apply { if (action != null) setAction(action) }

        /** For the notification's stop button. */
        fun stopIntent(context: Context): Intent = intent(context, ACTION_STOP)

        /** Leaves the car mode off for the rest of this trip. */
        fun skipCarIntent(context: Context): Intent = intent(context, ACTION_SKIP_CAR)

        /** Must be called while the app is on screen. */
        fun start(context: Context) = ContextCompat.startForegroundService(context, intent(context))

        /** Takes over a changed phrase or command, which are read when listening starts. */
        fun restart(context: Context) {
            if (!ListenerState.status.value.isActive) return
            stop(context)
            start(context)
        }

        /** Asks a running service to look at the lock state again. Call while the UI is visible. */
        fun recheck(context: Context) {
            if (ListenerState.status.value.isActive) context.startService(intent(context, ACTION_RECHECK))
        }

        /** Listens for a moment to try the phrase, without announcing it. */
        fun startForTest(context: Context) {
            pausedByApp = true
            start(context)
        }

        fun stopAfterTest(context: Context) {
            stop(context)
            AppSettings(context).listeningWanted = false
        }

        /** Stops for good: listening won't come back by itself. */
        fun stopByUser(context: Context) {
            AppSettings(context).listeningWanted = false
            pausedByApp = false
            context.stopService(intent(context))
        }

        /** Stops for now, e.g. to train a phrase. */
        fun stop(context: Context) {
            pausedByApp = ListenerState.status.value.isActive
            context.stopService(intent(context))
        }
    }
}
