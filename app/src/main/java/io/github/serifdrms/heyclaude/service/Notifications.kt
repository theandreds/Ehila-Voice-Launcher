package io.github.serifdrms.heyclaude.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.github.serifdrms.heyclaude.MainActivity
import io.github.serifdrms.heyclaude.R

/**
 * Every notification the app can show.
 *
 * Android insists on one while listening, and only the user can switch it off, in the system's
 * settings. It has a channel of its own, so that this leaves the other notifications alone.
 */
object Notifications {

    const val LISTENING_CHANNEL = "listening"
    private const val OLD_CHANNEL = "listening_visible" // Until version 0.6.0.
    private const val EVENT_CHANNEL = "events"
    private const val CAR_CHANNEL = "car_popup"
    private const val OLD_CAR_CHANNEL = "car" // Too quiet to pop up, and Android never raises a channel again.
    private const val RESUME_CHANNEL = "resume"

    const val LISTENING_ID = 1
    private const val RESUME_ID = 2
    private const val EVENT_ID = 3
    private const val CAR_ID = 4
    private const val EVENT_VISIBLE_MS = 6_000L

    fun createChannels(context: Context) {
        context.notifications.deleteNotificationChannel(OLD_CHANNEL)
        context.notifications.deleteNotificationChannel(OLD_CAR_CHANNEL)
        fun quiet(id: String, name: Int) =
            NotificationChannel(id, context.getString(name), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
        context.notifications.createNotificationChannels(
            listOf(
                quiet(LISTENING_CHANNEL, R.string.notification_channel),
                quiet(EVENT_CHANNEL, R.string.event_channel),
                // Pops up over other apps, without a sound: the microphone is listening.
                NotificationChannel(CAR_CHANNEL, context.getString(R.string.car_title), NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        setShowBadge(false)
                        setSound(null, null)
                    },
                NotificationChannel(
                    RESUME_CHANNEL, context.getString(R.string.resume_channel), NotificationManager.IMPORTANCE_DEFAULT,
                ),
            ),
        )
    }

    /** Whether the user gets to see the notification while the app listens. */
    fun isListeningShown(context: Context): Boolean = context.notifications.areNotificationsEnabled() &&
        context.notifications.getNotificationChannel(LISTENING_CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    /** What [status] is matters only while pausing: then it says so, and why. */
    fun listening(context: Context, phrase: String?, status: ListenerStatus): Notification {
        val pause = status as? ListenerStatus.Paused
        val stop = PendingIntent.getService(context, 1, ListenerService.stopIntent(context), PENDING_FLAGS)
        return builder(context, LISTENING_CHANNEL)
            .setContentTitle(
                when {
                    pause != null -> context.getString(R.string.status_paused)
                    phrase != null -> context.getString(R.string.notification_title_phrase, phrase)
                    else -> context.getString(R.string.notification_title)
                },
            )
            .setContentText(context.getString(pause?.reason ?: R.string.notification_text))
            .setContentIntent(openApp(context, 0, Intent(context, MainActivity::class.java)))
            .addAction(0, context.getString(R.string.action_stop), stop)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    /** Shows the change of [status], unless the user has swiped the notification away. */
    fun updateListening(context: Context, phrase: String?, status: ListenerStatus) {
        if (context.notifications.activeNotifications.none { it.id == LISTENING_ID }) return
        context.notifications.notify(LISTENING_ID, listening(context, phrase, status))
    }

    /** A silent note that disappears by itself after a few seconds. */
    fun announce(context: Context, text: Int) = context.notifications.notify(
        EVENT_ID,
        builder(context, EVENT_CHANNEL)
            .setContentTitle(context.getString(text))
            .setTimeoutAfter(EVENT_VISIBLE_MS)
            .setAutoCancel(true)
            .build(),
    )

    /** Offers to start listening again with one tap. */
    fun showReminder(context: Context) {
        createChannels(context) // After a reboot nothing else has done it yet.
        context.notifications.notify(
            RESUME_ID,
            builder(context, RESUME_CHANNEL)
                .setContentTitle(context.getString(R.string.resume_title))
                .setContentText(context.getString(R.string.resume_text))
                .setContentIntent(openApp(context, 2, MainActivity.resumeIntent(context)))
                .setAutoCancel(true)
                .build(),
        )
    }

    fun hideReminder(context: Context) = context.notifications.cancel(RESUME_ID)

    /** The car mode is on because the phone is connected to the car. Swiping this away leaves it on; the button doesn't. */
    fun showCar(context: Context) = context.notifications.notify(
        CAR_ID,
        builder(context, CAR_CHANNEL)
            .setContentTitle(context.getString(R.string.car_notification_title))
            .setContentText(context.getString(R.string.car_notification_text))
            .setContentIntent(openApp(context, 0, Intent(context, MainActivity::class.java)))
            .addAction(
                0, context.getString(R.string.car_turn_off),
                PendingIntent.getService(context, 4, ListenerService.skipCarIntent(context), PENDING_FLAGS),
            )
            .build(),
    )

    fun hideCar(context: Context) = context.notifications.cancel(CAR_ID)

    private fun builder(context: Context, channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_logo)
        .setColor(context.getColor(R.color.brand))

    private fun openApp(context: Context, requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(context, requestCode, intent, PENDING_FLAGS)

    private val Context.notifications: NotificationManager
        get() = getSystemService(NotificationManager::class.java)

    const val PENDING_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
}
