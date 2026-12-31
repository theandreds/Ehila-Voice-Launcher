package io.github.serifdrms.heyclaude.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.serifdrms.heyclaude.mayRecord
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge
import kotlin.concurrent.thread

/**
 * Brings listening back after a reboot, if it was on before.
 *
 * Android doesn't let an app open the microphone by itself after booting. Once Shizuku runs, it
 * can start the service for us. Until then a notification offers to do it with one tap.
 */
object AutoStart {

    private const val APP_START_MS = 1_500L

    fun isWanted(context: Context): Boolean =
        AppSettings(context).listeningWanted && !ListenerState.status.value.isActive && context.mayRecord

    /** Called on the main thread whenever Shizuku becomes available. */
    fun onShizukuAvailable(context: Context) {
        if (!AppSettings(context).autoStart || !isWanted(context)) return
        thread {
            Thread.sleep(APP_START_MS) // Let the app finish starting if the user is opening it.
            if (isWanted(context)) ShizukuBridge.startListening()
        }
    }
}

/** Runs after a reboot or an update of the app; both stop listening. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (AppSettings(context).autoStart && AutoStart.isWanted(context)) Notifications.showReminder(context)
    }
}
