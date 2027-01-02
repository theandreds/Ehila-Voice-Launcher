package io.github.serifdrms.heyclaude.ui

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.launch.VoiceCommands
import io.github.serifdrms.heyclaude.launch.WhatsApp
import io.github.serifdrms.heyclaude.service.ListenerService
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.settings.Chat
import io.github.serifdrms.heyclaude.settings.OwnApp

/** How a command looks and what it says. */
internal class CommandTexts(
    val option: Option,
    @DrawableRes val icon: Int,
    @StringRes val short: Int,
    @StringRes val title: Int,
    @StringRes val phrase: Int,
    /** What it does, in a few words; [description] says it in full. */
    @StringRes val brief: Int,
    @StringRes val description: Int,
    @StringRes val opening: Int,
    @StringRes val done: Int,
    @StringRes val waiting: Int,
    @StringRes val app: Int,
    /** Further phrases to pick from. The user's own words matter, not the app's language. */
    val examples: List<String>,
    /** The variants, in the order of AppSettings.commandMode. */
    val modes: List<Pair<Int, Int>>,
)

internal val VoiceCommand.texts: CommandTexts
    get() = when (this) {
        VoiceCommand.HOME -> CommandTexts(
            Option.WAY_HOME, R.drawable.ic_navigation, R.string.home_short, R.string.home_title, R.string.home_phrase,
            R.string.home_brief, R.string.home_desc, R.string.home_opening, R.string.home_started, R.string.home_waiting, R.string.app_maps,
            listOf("Portami a casa"),
            listOf(
                R.drawable.ic_car to R.string.home_car,
                R.drawable.ic_walk to R.string.home_walk,
                R.drawable.ic_bike to R.string.home_bike,
            ),
        )
        VoiceCommand.MUSIC -> CommandTexts(
            Option.MUSIC, R.drawable.ic_music, R.string.music_short, R.string.music_title, R.string.music_phrase,
            R.string.music_brief, R.string.music_desc, R.string.music_opening, R.string.music_started, R.string.music_waiting, R.string.app_spotify,
            listOf("Apri Spotify", "Metti la musica"),
            listOf(R.drawable.ic_play to R.string.music_play, R.drawable.ic_music to R.string.music_open),
        )
        VoiceCommand.PHONE -> CommandTexts(
            Option.PHONE, R.drawable.ic_call, R.string.phone_short, R.string.phone_title, R.string.phone_phrase,
            R.string.phone_brief, R.string.phone_desc, R.string.phone_opening, R.string.phone_started, R.string.phone_waiting, R.string.phone_short,
            listOf("Apri il telefono"),
            listOf(R.drawable.ic_call to R.string.phone_app, R.drawable.ic_keypad to R.string.phone_keypad),
        )
        // With a person chosen it looks like ChatTexts.
        VoiceCommand.WHATSAPP -> CommandTexts(
            Option.WHATSAPP, R.drawable.ic_chat, R.string.app_whatsapp, R.string.whatsapp_phrase, R.string.whatsapp_phrase,
            R.string.chat_brief, R.string.whatsapp_desc, R.string.chat_opening, R.string.chat_opening, R.string.chat_opening, R.string.app_whatsapp,
            listOf("Scrivi su WhatsApp"),
            emptyList(),
        )
        VoiceCommand.OWN_1, VoiceCommand.OWN_2, VoiceCommand.OWN_3 -> CommandTexts(
            Option.OWN, R.drawable.ic_tiles, R.string.own_phrase, R.string.own_phrase, R.string.own_phrase,
            R.string.own_brief, R.string.own_desc, R.string.own_opening, R.string.own_started, R.string.own_waiting, R.string.own_phrase,
            emptyList(),
            emptyList(),
        )
    }

/** The texts of a command that keeps an app depend on what it does with [app]. */
internal fun VoiceCommand.textsFor(app: OwnApp?): CommandTexts = if (app?.chat != null) ChatTexts else texts

private val ChatTexts = CommandTexts(
    Option.OWN, R.drawable.ic_chat, R.string.chat_phrase, R.string.chat_phrase, R.string.chat_phrase,
    R.string.chat_brief, R.string.chat_desc, R.string.chat_opening, R.string.chat_started, R.string.chat_waiting, R.string.own_phrase,
    emptyList(),
    emptyList(),
)

/** What the texts of a command of the user's own have a gap for: the person it writes to, or its app. */
internal val OwnApp.subject: String get() = chat?.name ?: name

@Composable
internal fun VoiceCommand.ownApp(): OwnApp? = if (keepsApp) AppSettings(LocalContext.current).ownApp(this) else null

/** The commands' settings, kept while the pages are open. */
internal class CommandStates(private val context: Context) {
    private val settings = AppSettings(context)
    private val phrases = mutableStateMapOf<VoiceCommand, String>().apply {
        VoiceCommand.entries.forEach { command -> VoiceCommands.phrase(context, command)?.let { put(command, it) } }
    }
    private val apps = mutableStateMapOf<VoiceCommand, OwnApp>().apply {
        // Without a recording it was never finished, and its place is still free.
        VoiceCommand.KeepingApp.filter { it in phrases || !it.isOwn }.forEach { command -> settings.ownApp(command)?.let { put(command, it) } }
    }
    private val on = mutableStateMapOf<VoiceCommand, Boolean>().apply {
        VoiceCommand.entries.forEach { put(it, settings.isOn(it)) }
    }
    private val modes = mutableStateMapOf<VoiceCommand, Int>().apply {
        VoiceCommand.entries.forEach { put(it, settings.commandMode(it)) }
    }
    var address by mutableStateOf(settings.homeAddress)
        private set

    fun phrase(command: VoiceCommand): String? = phrases[command]

    /** The user's own commands, in the order of their places. */
    val own: List<VoiceCommand> get() = VoiceCommand.Own.filter { it in apps }
    fun app(command: VoiceCommand): OwnApp? = apps[command]

    /** Where the next command can go, or null when all places are taken. */
    val free: VoiceCommand? get() = VoiceCommand.Own.firstOrNull { it !in apps }

    /** Gives a command of the user's own another icon; null is the app's own. */
    fun setIcon(command: VoiceCommand, icon: String?) {
        val app = apps[command]?.copy(icon = icon) ?: return
        apps[command] = app
        settings.setOwnApp(command, app)
    }

    /** Another person for a command that writes to one, or the same one again after a restored backup. */
    fun setChat(command: VoiceCommand, chat: Chat) {
        val before = isReady(command)
        val app = apps[command] ?: OwnApp(WhatsApp.PACKAGE, context.getString(R.string.app_whatsapp)).takeIf { command == VoiceCommand.WHATSAPP }
        // The same person again, after a restored backup, still speaks the same language.
        val same = app?.chat?.takeIf { it.name == chat.name }
        val changed = app?.copy(
            chat = chat.copy(language = chat.language ?: same?.language, translation = chat.translation ?: same?.translation),
        ) ?: return
        apps[command] = changed
        settings.setOwnApp(command, changed)
        if (before || !isReady(command)) return
        // Like the address: whoever has just completed it wants to use it.
        if (!command.isOwn) switch(command, true) else if (isWanted(command)) ListenerService.restart(context)
    }

    /** Takes over what was chosen elsewhere, in the window of the dictation. */
    fun refresh(command: VoiceCommand) {
        if (command in apps) settings.ownApp(command)?.let { apps[command] = it }
    }

    fun remove(command: VoiceCommand) {
        val heard = isWanted(command) && isReady(command)
        VoiceCommands.setOwn(context, command, null)
        apps.remove(command)
        phrases.remove(command)
        on[command] = false
        if (heard) ListenerService.restart(context)
    }

    /** Switched on by the user. It may still have to wait for what it needs. */
    fun isWanted(command: VoiceCommand): Boolean = on[command] == true
    fun mode(command: VoiceCommand): Int = modes[command] ?: 0

    /** With the address or the person it needs. */
    fun isComplete(command: VoiceCommand): Boolean = when (command) {
        VoiceCommand.HOME -> address.isNotBlank()
        VoiceCommand.WHATSAPP -> apps[command]?.chat?.isComplete == true
        else -> apps[command]?.chat?.isComplete != false
    }

    /** Trained too. */
    fun isReady(command: VoiceCommand): Boolean = phrases[command] != null && isComplete(command)

    fun switch(command: VoiceCommand, value: Boolean) {
        on[command] = value
        settings.setOn(command, value)
        if (isReady(command)) ListenerService.restart(context)
    }

    fun choose(command: VoiceCommand, mode: Int) {
        modes[command] = mode
        settings.setCommandMode(command, mode)
    }

    fun moveHome(place: String) {
        val before = isReady(VoiceCommand.HOME)
        address = place
        settings.homeAddress = place
        // Like after training: whoever has just completed a command wants to use it.
        if (isReady(VoiceCommand.HOME) && !before) switch(VoiceCommand.HOME, true)
    }
}
