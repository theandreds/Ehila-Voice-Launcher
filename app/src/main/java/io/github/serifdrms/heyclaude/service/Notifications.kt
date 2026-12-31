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
import io.github.serifdrms.heyclaude.settings.AppSettings

/**
 * Every notification the app can show.
 *
 * Android insists on one while listening, and only the user can block it. So there are two
 * channels for it: the user blocks the hidden one once, and from then on the app can show or hide
 * the notification by choosing between them.
 */
object Notifications {

    private const val HIDDEN_CHANNEL = "listening"
    private const val VISIBLE_CHANNEL = "listening_visible"
    private const val EVENT_CHANNEL = "events"
    private const val RESUME_CHANNEL = "resume"

    private const val HIDDEN_ID = 1
    private const val RESUME_ID = 2
    private const val EVENT_ID = 3
    private const val VISIBLE_ID = 4
    private const val EVENT_VISIBLE_MS = 6_000L

    fun createChannels(context: Context) {
        fun quiet(id: String, name: Int) =
            NotificationChannel(id, context.getString(name), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
        context.notifications.createNotificationChannels(
            listOf(
                quiet(HIDDEN_CHANNEL, R.string.notification_channel),
                quiet(VISIBLE_CHANNEL, R.string.notification_channel_visible),
                quiet(EVENT_CHANNEL, R.string.event_channel),
                NotificationChannel(
                    RESUME_CHANNEL, context.getString(R.string.resume_channel), NotificationManager.IMPORTANCE_DEFAULT,
                ),
            ),
        )
    }

    /** The channel used while listening, depending on whether the notification is wanted. */
    fun listeningChannel(settings: AppSettings): String =
        if (settings.showNotification) VISIBLE_CHANNEL else HIDDEN_CHANNEL

    /** A different id per channel makes Android remove the previous notification. */
    fun listeningId(settings: AppSettings): Int = if (settings.showNotification) VISIBLE_ID else HIDDEN_ID

    fun isBlocked(context: Context, channel: String): Boolean =
        context.notifications.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE

    fun listening(context: Context, settings: AppSettings, phrase: String?): Notification {
        val stop = PendingIntent.getService(context, 1, ListenerService.stopIntent(context), PENDING_FLAGS)
        return builder(context, listeningChannel(settings))
            .setContentTitle(
                phrase?.let { context.getString(R.string.notification_title_phrase, it) }
                    ?: context.getString(R.string.notification_title),
            )
            .setContentText(context.getString(R.string.notification_text))
            .setContentIntent(openApp(context, 0, Intent(context, MainActivity::class.java)))
            .addAction(0, context.getString(R.string.action_stop), stop)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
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

    private fun builder(context: Context, channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_logo)
        .setColor(context.getColor(R.color.brand))

    private fun openApp(context: Context, requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(context, requestCode, intent, PENDING_FLAGS)

    private val Context.notifications: NotificationManager
        get() = getSystemService(NotificationManager::class.java)

    const val PENDING_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
}
