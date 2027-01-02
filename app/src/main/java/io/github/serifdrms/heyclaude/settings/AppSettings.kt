// Modified by andreds; see CHANGELOG.md.
package io.github.serifdrms.heyclaude.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.serifdrms.heyclaude.launch.LaunchMethod
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.service.ListeningHours
import io.github.serifdrms.heyclaude.wakeword.ModelCatalog
import io.github.serifdrms.heyclaude.wakeword.PersonalStore
import kotlin.math.abs
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import org.json.JSONObject

/** When the edge of the screen lights up. */
enum class GlowMode {
    OFF,

    /** For a moment, when the phrase is recognised. */
    HEARD,

    /** From then on while the user speaks to Claude. */
    LISTENING,
}

/** When a short sound tells that the phrase was heard. */
enum class SoundMode {
    OFF,

    /** Only in car mode, where nobody looks at the screen. */
    CAR,
    ALWAYS,
}

/**
 * An app the user chose for a command of their own, with the name it had then. [icon] is the id of
 * the icon they picked for it, or null for the app's own. With [chat] the command writes to that
 * person instead of only opening the app.
 */
data class OwnApp(val packageName: String, val name: String, val icon: String? = null, val chat: Chat? = null)

/**
 * A person to write to. [number] is international, digits only, and empty after a backup was restored.
 * [language] is the tag of the one the user dictates to them in, or null if they haven't said.
 * [translation] is the tag of the one the text is then translated into, empty if it should stay as it
 * is, or null if they haven't said that either.
 */
data class Chat(val name: String, val number: String, val language: String? = null, val translation: String? = null) {
    val isComplete: Boolean get() = number.isNotEmpty()

    /** The language to translate from and the one to translate into, or null if there is nothing to do. */
    val languagePair: Pair<String, String>?
        get() = if (language == null || translation.isNullOrEmpty()) null else language to translation

    /** Without the number, so that it can't end up in a log. */
    override fun toString() = "Chat"
}

/**
 * Everything the user can choose. Cheap to create, so make one wherever it is needed; all of them
 * share the same values. To add a setting, add a key and a property, and list the key under
 * PORTABLE if it should go into a backup.
 */
class AppSettings(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Bring listening back after a reboot. */
    var autoStart by flag(KEY_AUTO_START, true)

    /** True from when the user starts listening until they stop it themselves. */
    var listeningWanted by flag(KEY_WANTED, false)

    /** The first-start guide has been completed or skipped. */
    var guideSeen by flag(KEY_GUIDE_SEEN, false)

    /** Vibrate when the phrase is recognised. */
    var vibrate by flag(KEY_VIBRATE, true)

    /** Play a short sound when the phrase is recognised. */
    var soundMode: SoundMode
        get() = prefs.getString(KEY_SOUND, null)?.let { name -> SoundMode.entries.firstOrNull { it.name == name } }
            ?: SoundMode.CAR
        set(value) = prefs.edit { putString(KEY_SOUND, value.name) }

    /** Light around the edge of the screen. */
    var glowMode: GlowMode
        get() = prefs.getString(KEY_GLOW, null)?.let { name -> GlowMode.entries.firstOrNull { it.name == name } }
            ?: GlowMode.LISTENING
        set(value) = prefs.edit { putString(KEY_GLOW, value.name) }

    /** Keep listening while the screen is off or locked. Uses more battery. */
    var listenWhenLocked by flag(KEY_LISTEN_LOCKED, true)

    /** Listen only between two times of the day. */
    var hoursOn by flag(KEY_HOURS, false)

    /** The two times, in minutes since midnight. */
    var hoursFrom by minuteOfDay(KEY_HOURS_FROM, 7 * 60)
    var hoursUntil by minuteOfDay(KEY_HOURS_UNTIL, 23 * 60)

    /** The hours to listen in, or null for always. */
    val listeningHours: ListeningHours? get() = if (hoursOn) ListeningHours(hoursFrom, hoursUntil) else null

    /** Stop listening once the phone hasn't been used for [idleMinutes]. */
    var idlePause by flag(KEY_IDLE, false)

    var idleMinutes: Int
        get() {
            val saved = prefs.getInt(KEY_IDLE_MINUTES, DEFAULT_IDLE_MINUTES)
            return IDLE_STOPS.minBy { abs(it - saved) }
        }
        set(value) = prefs.edit { putInt(KEY_IDLE_MINUTES, value) }

    private var pausesListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    /** Tells the running service when it may have to pause or resume. */
    fun onPausesChanged(block: (() -> Unit)?) {
        pausesListener?.let(prefs::unregisterOnSharedPreferenceChangeListener)
        pausesListener = block?.let { callback ->
            SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key in PAUSE_KEYS) callback()
            }.also(prefs::registerOnSharedPreferenceChangeListener)
        }
    }

    /** Name of the light/dark choice; see ThemeMode. */
    var themeMode by text(KEY_THEME_MODE)

    /** The two custom colours as six numbers: hue, saturation and lightness of each. */
    var customColors by text(KEY_CUSTOM_COLORS)

    /** Name of the colour theme; see ThemePreset. */
    var themeName: String?
        // Before there were themes, there was only a switch for the phone's colours.
        get() = prefs.getString(KEY_THEME, null) ?: if (prefs.getBoolean(KEY_PHONE_COLORS, false)) "PHONE" else null
        set(value) = prefs.edit { putString(KEY_THEME, value) }

    /** Id of the phrase to listen for: a bundled one or one the user trained. */
    var activePhrase: String
        get() = prefs.getString(KEY_PHRASE, null) ?: ModelCatalog.wakeWords.first().id
        set(value) = prefs.edit { putString(KEY_PHRASE, value) }

    var launchMethod: LaunchMethod
        get() = prefs.getString(KEY_LAUNCH_METHOD, null)
            ?.let { name -> LaunchMethod.entries.firstOrNull { it.name == name } }
            ?: LaunchMethod.ASSIST_KEY
        set(value) = prefs.edit { putString(KEY_LAUNCH_METHOD, value.name) }

    /** How long to stay quiet after a detection, so Claude gets the microphone to itself. */
    var cooldownSeconds: Int
        get() {
            // Older versions allowed longer pauses, so move to the nearest stop.
            val saved = prefs.getInt(KEY_COOLDOWN, DEFAULT_COOLDOWN)
            return COOLDOWN_STOPS.minBy { abs(it - saved) }
        }
        set(value) = prefs.edit { putInt(KEY_COOLDOWN, value) }

    // The bundled model and trained phrases score on different scales.
    private val isPersonal: Boolean get() = PersonalStore.isPersonal(activePhrase)
    private val thresholdKey: String get() = if (isPersonal) KEY_THRESHOLD_PERSONAL else KEY_THRESHOLD_BUNDLED

    var threshold: Float
        get() = prefs.getFloat(thresholdKey, recommendedThreshold)
        set(value) = prefs.edit { putFloat(thresholdKey, value.coerceIn(MIN_THRESHOLD, MAX_THRESHOLD)) }

    /** Where the sensitivity stands until it is changed, one of the [sensitivityStops]. */
    val recommendedThreshold: Float get() = if (isPersonal) PERSONAL_THRESHOLD else BUNDLED_THRESHOLD

    /** Levels the sensitivity slider stops at for the active phrase, from strictest to most sensitive. */
    val sensitivityStops: List<Float> get() = if (isPersonal) PERSONAL_STOPS else BUNDLED_STOPS

    /** Hears the phrase over loud music, such as a car radio, at the price of more false alarms. */
    var carMode by flag(KEY_CAR_MODE, false)

    /** Switch the car mode on by itself while the phone is connected to the car. */
    var carAuto by flag(KEY_CAR_AUTO, true)

    /** Open Spotify and start the music when the phone connects to the car. */
    var carMusic by flag(KEY_CAR_MUSIC, false)

    /** The Bluetooth address of the car, or null before one was picked. Like [homeAddress], it never goes into a backup. */
    val carAddress: String? get() = prefs.getString(KEY_CAR_ADDRESS, null)

    /** The car as Bluetooth calls it. */
    val carName: String? get() = prefs.getString(KEY_CAR_NAME, null)

    fun chooseCar(address: String, name: String) = prefs.edit {
        putString(KEY_CAR_ADDRESS, address)
        putString(KEY_CAR_NAME, name)
    }

    /**
     * The threshold to listen with. [inCar] it is the most sensitive stop, whatever the slider
     * says: music lowers the score of a phrase that was said well.
     */
    fun listeningThreshold(inCar: Boolean): Float = if (inCar) minOf(threshold, sensitivityStops.last()) else threshold

    private var sensitivityListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    /** Lets the running service pick up the slider and the car settings without a restart. */
    fun onSensitivityChanged(block: (() -> Unit)?) {
        sensitivityListener?.let(prefs::unregisterOnSharedPreferenceChangeListener)
        sensitivityListener = block?.let { callback ->
            SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key in SENSITIVITY_KEYS) callback()
            }.also(prefs::registerOnSharedPreferenceChangeListener)
        }
    }

    // Voice commands

    /** Whether to listen for a voice command. */
    fun isOn(command: VoiceCommand): Boolean = prefs.getBoolean(switchKey(command), false)

    fun setOn(command: VoiceCommand, value: Boolean) = prefs.edit { putBoolean(switchKey(command), value) }

    /** Which of its variants a command uses, as a position in the choices shown in the settings. */
    fun commandMode(command: VoiceCommand): Int = prefs.getInt(modeKey(command), 0)

    fun setCommandMode(command: VoiceCommand, value: Int) = prefs.edit {
        putInt(modeKey(command), value)
        if (command == VoiceCommand.HOME) remove(KEY_HOME_STARTED)
    }

    /** The app a command of the user's own opens, or null while that place is free. For WhatsApp, null until a person is chosen. */
    fun ownApp(command: VoiceCommand): OwnApp? {
        val app = prefs.getString(appKey(command), null) ?: return null
        val chat = prefs.getString(chatKey(command), null)?.let {
            Chat(
                it,
                prefs.getString(numberKey(command), null).orEmpty(),
                prefs.getString(languageKey(command), null),
                prefs.getString(translationKey(command), null),
            )
        }
        return OwnApp(app, prefs.getString(nameKey(command), null) ?: app, prefs.getString(iconKey(command), null), chat)
    }

    fun setOwnApp(command: VoiceCommand, app: OwnApp?) = prefs.edit {
        putString(appKey(command), app?.packageName)
        putString(nameKey(command), app?.name)
        putString(iconKey(command), app?.icon)
        putString(chatKey(command), app?.chat?.name)
        putString(numberKey(command), app?.chat?.number)
        putString(languageKey(command), app?.chat?.language)
        putString(translationKey(command), app?.chat?.translation)
    }

    /** Where home is. Never leaves the phone with a backup, so it is not in [PORTABLE]. */
    var homeAddress: String
        get() = prefs.getString(KEY_HOME_ADDRESS, null).orEmpty()
        set(value) = prefs.edit {
            putString(KEY_HOME_ADDRESS, value)
            remove(KEY_HOME_STARTED)
        }

    /** When the way home was last started, or 0 if it leads somewhere else by now. */
    var homeStarted: Long
        get() = prefs.getLong(KEY_HOME_STARTED, 0L)
        set(value) = prefs.edit { putLong(KEY_HOME_STARTED, value) }

    private fun switchKey(command: VoiceCommand) = command.id + "_command"
    private fun modeKey(command: VoiceCommand) = command.id + "_mode"

    private fun appKey(command: VoiceCommand) = command.id + "_app"
    private fun nameKey(command: VoiceCommand) = command.id + "_app_name"
    private fun iconKey(command: VoiceCommand) = command.id + "_app_icon"
    private fun chatKey(command: VoiceCommand) = command.id + "_chat"

    /** Like the home address, somebody's phone number never leaves the phone with a backup. */
    private fun numberKey(command: VoiceCommand) = command.id + "_chat_number"

    private fun languageKey(command: VoiceCommand) = command.id + "_dictation"
    private fun translationKey(command: VoiceCommand) = command.id + "_translation"

    private val commandKeys
        get() = VoiceCommand.entries.flatMap { listOf(switchKey(it), modeKey(it)) } +
            VoiceCommand.KeepingApp.flatMap {
                listOf(appKey(it), nameKey(it), iconKey(it), chatKey(it), languageKey(it), translationKey(it))
            }

    // Backup and reset

    /** Everything worth taking to another phone. What was never changed is null: it goes back to its default. */
    fun toJson(): JSONObject = JSONObject().also { json ->
        val all = prefs.all
        for (key in PORTABLE + commandKeys) {
            val value = all[key]
            json.put(key, if (value is Float) value.toDouble() else value ?: JSONObject.NULL)
        }
    }

    /**
     * Takes over known settings of the right type; anything else in [json] is ignored. A setting
     * that is missing altogether, as in files from version 0.7.0 and earlier, stays as it is.
     */
    fun fromJson(json: JSONObject) = prefs.edit {
        for (key in PORTABLE + commandKeys) if (json.has(key) && json.isNull(key)) remove(key)
        for (key in PORTABLE) {
            val value = json.opt(key)
            when (key) {
                in PORTABLE_FLAGS -> if (value is Boolean) putBoolean(key, value)
                in PORTABLE_THRESHOLDS ->
                    if (value is Number) putFloat(key, value.toFloat().coerceIn(MIN_THRESHOLD, MAX_THRESHOLD))
                KEY_COOLDOWN, KEY_IDLE_MINUTES -> if (value is Number) putInt(key, value.toInt())
                KEY_HOURS_FROM, KEY_HOURS_UNTIL ->
                    if (value is Number) putInt(key, value.toInt().coerceIn(0, LAST_MINUTE))
                // Becomes part of a file name, so take only ids the app could have made itself.
                KEY_PHRASE -> if (value is String && isKnownPhrase(value)) putString(key, value)
                else -> if (value is String) putString(key, value)
            }
        }
        for (command in VoiceCommand.entries) {
            (json.opt(switchKey(command)) as? Boolean)?.let { putBoolean(switchKey(command), it) }
            (json.opt(modeKey(command)) as? Number)?.let { putInt(modeKey(command), it.toInt().coerceAtLeast(0)) }
        }
        for (command in VoiceCommand.KeepingApp) {
            if (!json.has(appKey(command))) continue
            // The number here may belong to somebody else than the restored phrase names.
            remove(numberKey(command))
            remove(languageKey(command))
            remove(translationKey(command))
            remove(chatKey(command))
            val app = json.opt(appKey(command)) as? String ?: continue
            if (!PackageName.matches(app)) continue
            putString(appKey(command), app)
            putString(nameKey(command), (json.opt(nameKey(command)) as? String)?.take(LONGEST_NAME))
            putString(iconKey(command), (json.opt(iconKey(command)) as? String)?.take(LONGEST_NAME))
            (json.opt(chatKey(command)) as? String)?.let { putString(chatKey(command), it.take(LONGEST_NAME)) }
            (json.opt(languageKey(command)) as? String)?.takeIf(LanguageTag::matches)?.let { putString(languageKey(command), it) }
            (json.opt(translationKey(command)) as? String)?.takeIf { it.isEmpty() || LanguageTag.matches(it) }
                ?.let { putString(translationKey(command), it) }
        }
    }

    private fun isKnownPhrase(id: String) =
        PersonalStore.isValidId(id) || ModelCatalog.wakeWords.any { it.id == id }

    /** Forgets every choice, so the defaults apply again. Whether to listen is not a setting. */
    fun reset() = prefs.edit {
        for (key in PORTABLE + commandKeys + VoiceCommand.KeepingApp.map(::numberKey) + CAR_KEYS + KEY_CAR_MODE + KEY_HOME_ADDRESS + KEY_HOME_STARTED) remove(key)
    }

    // Properties that are nothing but a saved value

    private fun flag(key: String, default: Boolean) = object : ReadWriteProperty<AppSettings, Boolean> {
        override fun getValue(thisRef: AppSettings, property: KProperty<*>) = prefs.getBoolean(key, default)
        override fun setValue(thisRef: AppSettings, property: KProperty<*>, value: Boolean) =
            prefs.edit { putBoolean(key, value) }
    }

    private fun minuteOfDay(key: String, default: Int) = object : ReadWriteProperty<AppSettings, Int> {
        override fun getValue(thisRef: AppSettings, property: KProperty<*>) =
            prefs.getInt(key, default).coerceIn(0, LAST_MINUTE)
        override fun setValue(thisRef: AppSettings, property: KProperty<*>, value: Int) =
            prefs.edit { putInt(key, value) }
    }

    private fun text(key: String) = object : ReadWriteProperty<AppSettings, String?> {
        override fun getValue(thisRef: AppSettings, property: KProperty<*>) = prefs.getString(key, null)
        override fun setValue(thisRef: AppSettings, property: KProperty<*>, value: String?) =
            prefs.edit { putString(key, value) }
    }

    companion object {
        // The number goes up whenever the scale changes, because old values would mean something else.
        private const val KEY_THRESHOLD_BUNDLED = "threshold_bundled_2"
        private const val KEY_THRESHOLD_PERSONAL = "threshold_personal_3"
        private const val KEY_CAR_MODE = "car_mode" // Not in a backup: it is about right now.
        private const val KEY_CAR_AUTO = "car_auto"
        private const val KEY_CAR_MUSIC = "car_music"
        private const val KEY_CAR_ADDRESS = "car_address"
        private const val KEY_CAR_NAME = "car_name"
        private const val KEY_PHRASE = "active_phrase"
        private const val KEY_AUTO_START = "auto_start"
        private const val KEY_HOME_ADDRESS = "home_address"
        private const val KEY_HOME_STARTED = "home_started"
        private const val KEY_GUIDE_SEEN = "guide_seen"
        private const val KEY_WANTED = "listening_wanted"
        private const val KEY_PHONE_COLORS = "phone_colors"
        private const val KEY_THEME = "theme"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_CUSTOM_COLORS = "custom_colors"
        private const val KEY_VIBRATE = "vibrate"
        private const val KEY_SOUND = "heard_sound"
        private const val KEY_GLOW = "edge_glow"
        private const val KEY_LAUNCH_METHOD = "launch_method"
        private const val KEY_LISTEN_LOCKED = "listen_when_locked"
        private const val KEY_COOLDOWN = "cooldown_seconds"
        private const val KEY_HOURS = "listening_hours"
        private const val KEY_HOURS_FROM = "listening_hours_from"
        private const val KEY_HOURS_UNTIL = "listening_hours_until"
        private const val KEY_IDLE = "idle_pause"
        private const val KEY_IDLE_MINUTES = "idle_minutes"

        private val PORTABLE_FLAGS =
            setOf(KEY_AUTO_START, KEY_PHONE_COLORS, KEY_VIBRATE, KEY_LISTEN_LOCKED, KEY_CAR_AUTO, KEY_HOURS, KEY_IDLE)
        private val PORTABLE_THRESHOLDS = setOf(KEY_THRESHOLD_BUNDLED, KEY_THRESHOLD_PERSONAL)
        private val SENSITIVITY_KEYS = PORTABLE_THRESHOLDS + KEY_CAR_MODE + KEY_CAR_AUTO + KEY_CAR_ADDRESS
        private val PAUSE_KEYS = setOf(KEY_HOURS, KEY_HOURS_FROM, KEY_HOURS_UNTIL, KEY_IDLE, KEY_IDLE_MINUTES)
        private val PORTABLE = PORTABLE_FLAGS + PORTABLE_THRESHOLDS + PAUSE_KEYS +
            setOf(KEY_COOLDOWN, KEY_PHRASE, KEY_THEME, KEY_THEME_MODE, KEY_CUSTOM_COLORS, KEY_LAUNCH_METHOD, KEY_SOUND, KEY_GLOW)

        // Not in a backup: another phone is paired with its own devices.
        private val CAR_KEYS = setOf(KEY_CAR_MUSIC, KEY_CAR_ADDRESS, KEY_CAR_NAME)

        private val PackageName = Regex("""[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+""")
        private val LanguageTag = Regex("[A-Za-z]{2,3}(-[A-Za-z0-9]{2,8})*")
        private const val LONGEST_NAME = 80

        // The model's author found that real voices need a low threshold.
        private const val BUNDLED_THRESHOLD = 0.25f
        private const val PERSONAL_THRESHOLD = 0.59f
        private const val MIN_THRESHOLD = 0.05f
        private const val MAX_THRESHOLD = 0.9f
        private const val DEFAULT_COOLDOWN = 3
        private const val DEFAULT_IDLE_MINUTES = 15
        private const val LAST_MINUTE = 24 * 60 - 1

        // Chosen by measuring recognition against false alarms on simulated Italian speech.
        private val PERSONAL_STOPS = listOf(0.8f, 0.73f, 0.66f, 0.59f, 0.52f, 0.45f, 0.38f)
        private val BUNDLED_STOPS = listOf(0.7f, 0.5f, 0.35f, 0.25f, 0.18f, 0.12f, 0.08f)

        /** Seconds the slider can stop at. */
        val COOLDOWN_STOPS = listOf(1, 2, 3, 4, 5)

        /** Minutes without use the other slider can stop at. */
        val IDLE_STOPS = listOf(1, 2, 5, 10, 15, 30, 60)
    }
}
