// Modified by andreds; see CHANGELOG.md.
package io.github.serifdrms.heyclaude.shizuku

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import io.github.serifdrms.heyclaude.BuildConfig
import io.github.serifdrms.heyclaude.launch.HomeCommand
import io.github.serifdrms.heyclaude.service.ListenTile
import io.github.serifdrms.heyclaude.service.ListenerService
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Runs in a separate process that Shizuku starts with shell (adb) privileges.
 *
 * It deliberately exposes exactly six fixed operations. Nothing in it takes a command or arguments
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
        val process = ProcessBuilder("/system/bin/dumpsys", "-t", "3", "activity", "services", HomeCommand.MAPS_PACKAGE)
            .redirectErrorStream(true)
            .start()
        val busy = process.inputStream.bufferedReader().useLines { lines -> lines.any { "isForeground=true" in it } }
        process.destroy()
        busy
    } catch (e: Exception) {
        Log.e(TAG, "Could not look at Google Maps", e)
        false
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
