// Modified by andreds; see CHANGELOG.md.
package io.github.serifdrms.heyclaude.shizuku

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import io.github.serifdrms.heyclaude.BuildConfig
import io.github.serifdrms.heyclaude.launch.HomeCommand
import io.github.serifdrms.heyclaude.launch.MapsTrip
import io.github.serifdrms.heyclaude.service.ListenTile
import io.github.serifdrms.heyclaude.service.ListenerService
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Runs in a separate process that Shizuku starts with shell (adb) privileges.
 *
 * It deliberately exposes exactly seven fixed operations. Nothing in it takes a command or arguments
 * from the caller, so the privileged process can't be used for anything else.
 */
class AssistKeyService() : IAssistKeyService.Stub() {

    @Keep
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : this()

    override fun destroy() {
        exitProcess(0)
    }

    override fun pressAssistKey(): Boolean = run("/system/bin/input", "keyevent", "KEYCODE_ASSIST")

    override fun wakeScreen(): Boolean = run("/system/bin/input", "keyevent", "KEYCODE_WAKEUP")

    override fun showUnlockPrompt(): Boolean = run("/system/bin/wm", "dismiss-keyguard")

    override fun startListening(): Boolean = run(
        "/system/bin/am", "start-foreground-service", "--user", "current",
        "-n", "${BuildConfig.APPLICATION_ID}/${ListenerService::class.java.name}",
    )

    override fun setTileShown(shown: Boolean): Boolean = run(
        "/system/bin/cmd", "statusbar", if (shown) "add-tile" else "remove-tile",
        "${BuildConfig.APPLICATION_ID}/${ListenTile::class.java.name}",
    )

    override fun isMapsBusy(): Boolean = try {
        dump("activity", "services", HomeCommand.MAPS_PACKAGE) { lines -> lines.any { "isForeground=true" in it } }
    } catch (e: Exception) {
        Log.e(TAG, "Could not look at Google Maps", e)
        false
    }

    override fun mapsTrip(): Int = try {
        val trip = if (dump("activity", "services", HomeCommand.MAPS_PACKAGE) { MapsTrip.isNavigating(it) }) {
            dump("activity", HomeCommand.MAPS_PACKAGE) { MapsTrip.travelMode(it) }
        } else {
            MapsTrip.NONE
        }
        trip.ordinal
    } catch (e: Exception) {
        Log.e(TAG, "Could not look at Google Maps", e)
        -1
    }

    /** Hands one of Android's status reports to [read], line by line. */
    private fun <T> dump(vararg what: String, read: (Sequence<String>) -> T): T {
        val process = ProcessBuilder("/system/bin/dumpsys", "-t", "3", *what).redirectErrorStream(true).start()
        return try {
            process.inputStream.bufferedReader().useLines(read)
        } finally {
            process.destroy()
        }
    }

    private fun run(vararg command: String): Boolean = try {
        val process = ProcessBuilder(*command)
            .redirectErrorStream(true)
            .start()
        val finished = process.waitFor(5, TimeUnit.SECONDS)
        if (!finished) process.destroy()
        finished && process.exitValue() == 0
    } catch (e: Exception) {
        Log.e(TAG, "${command.last()} failed", e)
        false
    }

    private companion object {
        const val TAG = "AssistKeyService"
    }
}
