package io.github.serifdrms.heyclaude.ui

import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.ClaudeLauncher
import io.github.serifdrms.heyclaude.launch.LaunchMethod
import io.github.serifdrms.heyclaude.launch.LaunchResult
import io.github.serifdrms.heyclaude.open
import io.github.serifdrms.heyclaude.service.Chime
import io.github.serifdrms.heyclaude.service.EdgeGlow
import io.github.serifdrms.heyclaude.service.ListenerService
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.settings.GlowMode
import io.github.serifdrms.heyclaude.settings.SoundMode
import io.github.serifdrms.heyclaude.shizuku.ShizukuStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SettingsPage(
    settings: AppSettings,
    method: LaunchMethod,
    shizuku: ShizukuStatus,
    onRestored: (message: Int) -> Unit,
    onFind: (Option) -> Unit,
    onGuide: () -> Unit,
    onTour: () -> Unit,
    setup: SetupState,
    onSetupChanged: () -> Unit,
    onMethod: (LaunchMethod) -> Unit,
) {
    PageTitle(stringResource(R.string.tab_settings))
    SettingsSearch(onFind)
    SettingsGroup(R.string.category_listening) {
        SettingsSection(Section.OPENING, first = true) {
            Box(Modifier.findable(Option.OPENING)) { OpeningPanel(method, shizuku, onMethod) }
        }
        SettingsSection(Section.CAR) { CarPanel(settings, shizuku, setup.maps) }
        SettingsSection(Section.BEHAVIOUR) { BehaviourPanel(settings) }
    }
    SettingsGroup(R.string.category_look) {
        SettingsSection(Section.LOOK, first = true) { LookPanel() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SettingsSection(Section.LANGUAGE) {
                Box(Modifier.findable(Option.LANGUAGE)) { LanguagePanel() }
            }
        }
        SettingsSection(Section.SHADE) { ShadePanel() }
    }
    SettingsGroup(R.string.category_more) {
        SettingsSection(Section.BACKUP, first = true) {
            Box(Modifier.findable(Option.BACKUP)) {
                BackupPanel(onRestored = { onRestored(R.string.backup_restored) })
            }
            Box(Modifier.findable(Option.RESET)) {
                ResetPanel(onReset = { onRestored(R.string.reset_done) })
            }
        }
        SettingsSection(Section.SETUP) {
            Panel(Modifier.findable(Option.SETUP)) {
                val onText = { onMethod(LaunchMethod.ASSIST_INTENT) }
                SetupSteps(SetupStep.entries, setup, shizuku, onText.takeIf { method == LaunchMethod.ASSIST_KEY }, onSetupChanged)
            }
        }
        SettingsSection(Section.HELP) {
            Box(Modifier.findable(Option.HELP)) { HelpPanel(onGuide, onTour, onFind) }
        }
        SettingsSection(Section.ABOUT) {
            Box(Modifier.findable(Option.ABOUT)) { AboutPanel() }
        }
    }
    val shortcuts = listOf(Option.SHARE, Option.SUPPORT, Option.FEEDBACK).filter { it.available }
    if (shortcuts.isNotEmpty()) {
        Shortcuts(shortcuts.mapNotNull { it.section }) { section ->
            when (section) {
                Section.SHARE -> Box(Modifier.findable(Option.SHARE)) { SharePanel() }
                Section.SUPPORT -> Box(Modifier.findable(Option.SUPPORT)) { SupportPanel() }
                else -> Box(Modifier.findable(Option.FEEDBACK)) { FeedbackPanel() }
            }
        }
    }
}

/** Voice mode or text chat. */
@Composable
internal fun LaunchMethodChoice(method: LaunchMethod, voiceDescription: String, onChoose: (LaunchMethod) -> Unit) {
    ChoiceRow(
        title = stringResource(R.string.launch_voice),
        description = voiceDescription,
        selected = method == LaunchMethod.ASSIST_KEY,
        onClick = { onChoose(LaunchMethod.ASSIST_KEY) },
        icon = R.drawable.ic_mic,
    )
    ChoiceRow(
        title = stringResource(R.string.launch_text),
        description = stringResource(R.string.launch_text_desc),
        selected = method == LaunchMethod.ASSIST_INTENT,
        onClick = { onChoose(LaunchMethod.ASSIST_INTENT) },
        icon = R.drawable.ic_chat,
    )
}

@Composable
private fun OpeningPanel(method: LaunchMethod, shizuku: ShizukuStatus, onChoose: (LaunchMethod) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tested by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<LaunchResult?>(null) }

    fun test(delayMs: Long) {
        val app = context.applicationContext
        if (delayMs > 0) Toast.makeText(app, R.string.launch_test_delayed_toast, Toast.LENGTH_LONG).show()
        scope.launch {
            delay(delayMs)
            tested = true
            result = null
            result = withContext(Dispatchers.IO) { ClaudeLauncher.launch(app, method) }
        }
    }

    Panel {
        Entry {
            LaunchMethodChoice(
                method,
                stringResource(
                    if (shizuku == ShizukuStatus.READY) R.string.launch_voice_desc else R.string.launch_voice_needs_shizuku,
                ),
                onChoose,
            )
        }
        Entry {
            Box(Modifier.findable(Option.OPENING_TEST)) {
                Label(stringResource(R.string.launch_test_title), stringResource(R.string.launch_test_desc), Modifier.enter(Entrance.SLIDE), icon = R.drawable.ic_flask)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                PillButton(stringResource(R.string.launch_test_now), { test(0) })
                PillButton(stringResource(R.string.launch_test_delayed), { test(5_000) })
            }
            Outcome(if (tested) resultText(result) else null)
        }
    }
}

/** What happens by itself in the car. Car mode itself is switched on the home page. */
@Composable
private fun CarPanel(settings: AppSettings, shizuku: ShizukuStatus, maps: Boolean) {
    var automatic by remember { mutableStateOf(settings.carAuto) }
    Panel {
        if (maps) {
            Entry {
                Box(Modifier.findable(Option.CAR_AUTO)) {
                    ToggleRow(
                        stringResource(R.string.car_auto_title),
                        stringResource(if (shizuku == ShizukuStatus.READY) R.string.car_auto_desc else R.string.car_auto_needs_shizuku),
                        automatic, R.drawable.ic_navigation,
                    ) {
                        automatic = it
                        settings.carAuto = it
                    }
                }
            }
        }
        Entry { Box(Modifier.findable(Option.CAR_MUSIC)) { CarMusicChoice(settings) } }
    }
}

@Composable
private fun BehaviourPanel(settings: AppSettings) {
    val context = LocalContext.current
    var locked by remember { mutableStateOf(settings.listenWhenLocked) }
    var vibrate by remember { mutableStateOf(settings.vibrate) }
    var autoStart by remember { mutableStateOf(settings.autoStart) }
    var cooldown by remember { mutableIntStateOf(settings.cooldownSeconds) }

    Panel {
        Entry {
            Box(Modifier.findable(Option.LOCKED)) {
                ToggleRow(stringResource(R.string.locked_title), stringResource(R.string.locked_desc), locked, R.drawable.ic_lock) {
                    locked = it
                    settings.listenWhenLocked = it
                    ListenerService.recheck(context)
                }
            }
        }
        Entry { Box(Modifier.findable(Option.HOURS)) { HoursChoice(settings) } }
        Entry { Box(Modifier.findable(Option.IDLE)) { IdleChoice(settings) } }
        Entry {
            Box(Modifier.findable(Option.AUTO_START)) {
                ToggleRow(
                    stringResource(R.string.auto_start_title), stringResource(R.string.auto_start_desc),
                    autoStart, R.drawable.ic_power,
                ) {
                    autoStart = it
                    settings.autoStart = it
                }
            }
        }
        Entry {
            Box(Modifier.findable(Option.VIBRATE)) {
                ToggleRow(stringResource(R.string.vibrate_title), stringResource(R.string.vibrate_desc), vibrate, R.drawable.ic_vibration) {
                    vibrate = it
                    settings.vibrate = it
                }
            }
        }
        Entry { Box(Modifier.findable(Option.SOUND)) { SoundChoice(settings) } }
        Entry { Box(Modifier.findable(Option.GLOW)) { GlowChoice(settings) } }
        Entry {
            Box(Modifier.findable(Option.COOLDOWN)) {
                Label(stringResource(R.string.cooldown_label, cooldown), stringResource(R.string.cooldown_desc), Modifier.enter(Entrance.SLIDE), icon = R.drawable.ic_timer)
            }
            NumberSlider(AppSettings.COOLDOWN_STOPS, cooldown, onChange = { cooldown = it }, onFinished = { settings.cooldownSeconds = cooldown })
        }
    }
}

/** Off, only in car mode, or always. Each choice but off plays the sound. */
@Composable
private fun SoundChoice(settings: AppSettings) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(settings.soundMode) }

    fun choose(value: SoundMode) {
        mode = value
        settings.soundMode = value
        if (value != SoundMode.OFF) scope.launch(Dispatchers.IO) { Chime.play() }
    }

    Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
        ToggleRow(
            stringResource(R.string.sound_title), stringResource(R.string.sound_desc), mode != SoundMode.OFF, R.drawable.ic_sound,
        ) { choose(if (it) SoundMode.CAR else SoundMode.OFF) }
        AnimatedVisibility(mode != SoundMode.OFF, enter = unfold, exit = fold) {
            Segmented(
                options = listOf(stringResource(R.string.sound_car), stringResource(R.string.sound_always)),
                selected = if (mode == SoundMode.ALWAYS) 1 else 0,
                onSelect = { choose(if (it == 1) SoundMode.ALWAYS else SoundMode.CAR) },
            )
        }
    }
}

/** Off, for a moment, or as long as Claude listens. Each choice shows itself on the real screen. */
@Composable
private fun GlowChoice(settings: AppSettings) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(settings.glowMode) }
    var allowed by remember { mutableStateOf(EdgeGlow.isAllowed(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = EdgeGlow.isAllowed(context)
        onPauseOrDispose { }
    }

    fun choose(value: GlowMode) {
        mode = value
        settings.glowMode = value
        if (value != GlowMode.OFF) EdgeGlow.preview(context)
    }

    Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
        ToggleRow(
            stringResource(R.string.glow_title), stringResource(R.string.glow_desc), mode != GlowMode.OFF, R.drawable.ic_glow,
        ) { choose(if (it) GlowMode.LISTENING else GlowMode.OFF) }
        AnimatedVisibility(mode != GlowMode.OFF, enter = unfold, exit = fold) {
            if (allowed) {
                Segmented(
                    options = listOf(stringResource(R.string.glow_heard), stringResource(R.string.glow_listening)),
                    selected = if (mode == GlowMode.LISTENING) 1 else 0,
                    onSelect = { choose(if (it == 1) GlowMode.LISTENING else GlowMode.HEARD) },
                )
            } else {
                SetupRow(
                    R.drawable.ic_layers, R.string.setup_overlay, stringResource(R.string.glow_overlay_desc),
                    done = false, action = R.string.open_settings,
                ) { context.open(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}") }
            }
        }
    }
}

/** A slider with a few numbers to choose from, written below it. */
@Composable
internal fun NumberSlider(stops: List<Int>, value: Int, onChange: (Int) -> Unit, onFinished: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
        StopSlider(
            count = stops.size,
            index = stops.indexOf(value).coerceAtLeast(0),
            onChange = { onChange(stops[it]) },
            onFinished = onFinished,
        )
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            stops.forEach { stop ->
                Text(
                    stop.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (stop == value) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(28.dp),
                )
            }
        }
    }
}
