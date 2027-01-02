package io.github.serifdrms.heyclaude.launch

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.util.Log
import android.view.KeyEvent
import io.github.serifdrms.heyclaude.dictation.DictationActivity
import io.github.serifdrms.heyclaude.isInstalled
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.settings.OwnApp
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge
import io.github.serifdrms.heyclaude.wakeword.PersonalModel
import io.github.serifdrms.heyclaude.wakeword.PersonalStore

/** Things that can be asked for directly, each with its own trained phrase. [id] is part of saved names. */
enum class VoiceCommand(val id: String, /** The app it can't do without. */ val app: String?) {
    HOME("home", HomeCommand.MAPS_PACKAGE),
    MUSIC("music", "com.spotify.music"),
    PHONE("phone", null),

    /** Writes to one person, whom AppSettings.ownApp keeps too. */
    WHATSAPP("whatsapp", WhatsApp.PACKAGE),

    /** Places for commands of the user's own, each opening an app they chose or writing to a person; see AppSettings.ownApp. */
    OWN_1("own1", null),
    OWN_2("own2", null),
    OWN_3("own3", null),
    ;

    val isOwn: Boolean get() = this in Own

    /** Whether AppSettings.ownApp has something about it. */
    val keepsApp: Boolean get() = isOwn || this == WHATSAPP

    companion object {
        /** Few on purpose: every further phrase can be mistaken for something else that was said. */
        val Own = listOf(OWN_1, OWN_2, OWN_3)
        val Included = entries - Own.toSet()
        val KeepingApp = entries.filter { it.keepsApp }

        fun of(id: String): VoiceCommand? = entries.firstOrNull { it.id == id }
    }
}

object VoiceCommands {

    /** The variant of [VoiceCommand.MUSIC] that also presses play. */
    const val MUSIC_PLAY = 0

    private const val TAG = "VoiceCommands"
    private const val PLAYER_START_MS = 2_500L
    private const val PLAYER_ANSWER_MS = 2_000L
    private const val LONGEST_TRIP_MS = 12 * 60 * 60 * 1000L
    private const val REPEATED_MS = 2 * 60 * 1000L

    /** The trained phrases of [command]; normally one. */
    fun store(context: Context, command: VoiceCommand) = PersonalStore(context, command.id + "_command")

    /** The phrase as the user named it, or null before it has been trained. */
    fun phrase(context: Context, command: VoiceCommand): String? = store(context, command).latest()?.phrase

    /** Whether the phrase was recorded before the app learned to hear it over music. */
    fun isDated(context: Context, command: VoiceCommand): Boolean = store(context, command).latest()?.knowsMusic == false

    /** The trained commands that are switched on and have all they need, by id. */
    fun models(context: Context): Map<String, PersonalModel> {
        val settings = AppSettings(context)
        return VoiceCommand.entries
            .filter { settings.isOn(it) }
            .filter { it != VoiceCommand.HOME || settings.homeAddress.isNotBlank() }
            .filter { it != VoiceCommand.WHATSAPP || settings.ownApp(it)?.chat != null }
            .filter { !it.keepsApp || settings.ownApp(it)?.let { app -> app.chat?.isComplete != false } == true }
            .mapNotNull { command ->
                val store = store(context, command)
                store.latest()?.let { store.load(it.id) }?.let { command.id to it }
            }
            .toMap()
    }

    /**
     * Replaces an earlier training and switches the command on. A new command of the user's own only
     * comes into being here, with [newApp], so that one that was given up half way leaves nothing behind.
     */
    fun save(context: Context, command: VoiceCommand, model: PersonalModel, newApp: OwnApp? = null) {
        if (newApp != null) setOwn(context, command, newApp)
        val store = store(context, command)
        val old = store.list()
        store.save(model)
        old.forEach { store.delete(it.id) }
        AppSettings(context).setOn(command, true)
    }

    fun forgetAll(context: Context) = VoiceCommand.entries.forEach { store(context, it).deleteAll() }

    /** The package of the app [command] can't do without, if there is one. */
    fun app(context: Context, command: VoiceCommand): String? = when {
        command.isOwn -> AppSettings(context).ownApp(command)?.packageName
        command == VoiceCommand.WHATSAPP -> WhatsApp.installed(context) ?: command.app
        else -> command.app
    }

    fun isAppInstalled(context: Context, command: VoiceCommand): Boolean =
        app(context, command)?.let(context::isInstalled) ?: !command.isOwn

    /** Starts a command of the user's own for [app], without what was recorded there before. */
    fun setOwn(context: Context, command: VoiceCommand, app: OwnApp?) {
        store(context, command).deleteAll()
        AppSettings(context).apply {
            setOn(command, false)
            setOwnApp(command, app)
        }
    }

    /** Android only lets an app open another from the background with this permission. */
    fun mayOpenFromBackground(context: Context): Boolean = Settings.canDrawOverlays(context)

    /**
     * Does what the command says, in the variant chosen for it unless [mode] is another. [visible] when the app itself is on screen and needs no
     * permission. Can take a few seconds, so call it off the main thread. Never logs the address.
     */
    fun launch(
        context: Context,
        command: VoiceCommand,
        visible: Boolean = false,
        mode: Int = AppSettings(context).commandMode(command),
    ): LaunchResult {
        if (!isAppInstalled(context, command)) return LaunchResult.COMMAND_NO_APP
        if (!visible && !mayOpenFromBackground(context)) return LaunchResult.COMMAND_NOT_ALLOWED
        val settings = AppSettings(context)
        // Asking Maps again would make it ask whether to leave the current navigation.
        val underway = command == VoiceCommand.HOME && isGoingHome(settings)
        val intent = when (command) {
            VoiceCommand.HOME ->
                if (underway) {
                    context.packageManager.getLaunchIntentForPackage(HomeCommand.MAPS_PACKAGE)
                } else {
                    HomeCommand.navigate(settings.homeAddress, mode)
                }
            VoiceCommand.MUSIC -> command.app?.let(context.packageManager::getLaunchIntentForPackage)
            VoiceCommand.PHONE -> phone(context, keypad = mode == 1)
            VoiceCommand.WHATSAPP -> DictationActivity.intent(context, command)
            VoiceCommand.OWN_1, VoiceCommand.OWN_2, VoiceCommand.OWN_3 ->
                if (settings.ownApp(command)?.chat != null) {
                    DictationActivity.intent(context, command)
                } else {
                    app(context, command)?.let(context.packageManager::getLaunchIntentForPackage)
                }
        } ?: return LaunchResult.COMMAND_NO_APP
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No app for ${command.id}")
            return LaunchResult.COMMAND_NO_APP
        } catch (e: SecurityException) {
            Log.w(TAG, "Launch refused for ${command.id}")
            return LaunchResult.COMMAND_NOT_ALLOWED
        }
        if (underway) return LaunchResult.COMMAND_ALREADY
        if (command == VoiceCommand.HOME) settings.homeStarted = System.currentTimeMillis()
        if (command == VoiceCommand.MUSIC && mode == MUSIC_PLAY) play(context, command.app)
        return LaunchResult.COMMAND_DONE
    }

    /**
     * True if this app started the way home and Maps is still at it. Without Shizuku nobody can
     * tell, so then only a request that follows shortly after counts as a repetition.
     */
    private fun isGoingHome(settings: AppSettings): Boolean {
        val since = System.currentTimeMillis() - settings.homeStarted
        if (since !in 0..LONGEST_TRIP_MS) return false
        return ShizukuBridge.isMapsBusy() ?: (since < REPEATED_MS)
    }

    /** The phone app as its icon opens it, or straight to the keypad. Neither calls anyone. */
    private fun phone(context: Context, keypad: Boolean): Intent {
        val app = context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        return app?.takeUnless { keypad }?.let(context.packageManager::getLaunchIntentForPackage)
            ?: Intent(Intent.ACTION_DIAL)
    }

    /** Presses "play" the way a headset does, which continues where the user left off. */
    private fun play(context: Context, player: String?) {
        val audio = context.getSystemService(AudioManager::class.java)
        Thread.sleep(PLAYER_START_MS)
        if (audio.isMusicActive) return
        val now = SystemClock.uptimeMillis()
        val keys = listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)
            .map { KeyEvent(now, now, it, KeyEvent.KEYCODE_MEDIA_PLAY, 0) }
        // To the player itself first; otherwise Android picks the app that played last.
        keys.forEach {
            context.sendOrderedBroadcast(
                Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(player).putExtra(Intent.EXTRA_KEY_EVENT, it), null,
            )
        }
        Thread.sleep(PLAYER_ANSWER_MS)
        if (!audio.isMusicActive) keys.forEach(audio::dispatchMediaKeyEvent)
    }
}
