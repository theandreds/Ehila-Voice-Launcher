package io.github.serifdrms.heyclaude.ui

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.isGranted
import io.github.serifdrms.heyclaude.isInstalled
import io.github.serifdrms.heyclaude.launch.ClaudeLauncher
import io.github.serifdrms.heyclaude.launch.HomeCommand
import io.github.serifdrms.heyclaude.launch.LaunchMethod
import io.github.serifdrms.heyclaude.mayRecord
import io.github.serifdrms.heyclaude.open
import io.github.serifdrms.heyclaude.openStore
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge
import io.github.serifdrms.heyclaude.shizuku.ShizukuStatus
import kotlinx.coroutines.delay

private const val SETTLE_MS = 1_500L

internal data class SetupState(
    val microphone: Boolean,
    val notifications: Boolean,
    val overlay: Boolean,
    val battery: Boolean,
    val claudeInstalled: Boolean,
    /** Null when Android won't say. */
    val claudeIsAssistant: Boolean?,
    val maps: Boolean,
)

internal fun readSetup(context: Context): SetupState {
    val power = context.getSystemService(PowerManager::class.java)
    return SetupState(
        microphone = context.mayRecord,
        notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.isGranted(Manifest.permission.POST_NOTIFICATIONS),
        overlay = Settings.canDrawOverlays(context),
        battery = power.isIgnoringBatteryOptimizations(context.packageName),
        claudeInstalled = context.isInstalled(ClaudeLauncher.PACKAGE),
        claudeIsAssistant = runCatching {
            Settings.Secure.getString(context.contentResolver, "assistant")
        }.getOrNull()?.startsWith(ClaudeLauncher.PACKAGE + "/"),
        maps = context.isInstalled(HomeCommand.MAPS_PACKAGE),
    )
}

/** What still keeps the app from working as chosen. Claude's role doesn't count when Android won't tell. */
internal fun missingSteps(setup: SetupState, shizuku: ShizukuStatus, method: LaunchMethod): List<SetupStep> {
    val voice = method == LaunchMethod.ASSIST_KEY
    return SetupStep.entries.filterNot { step ->
        when (step) {
            SetupStep.MICROPHONE -> setup.microphone
            SetupStep.NOTIFICATIONS -> setup.notifications
            SetupStep.BATTERY -> setup.battery
            SetupStep.OVERLAY -> setup.overlay
            SetupStep.CLAUDE -> setup.claudeInstalled
            SetupStep.ASSISTANT -> !voice || setup.claudeIsAssistant != false
            SetupStep.SHIZUKU -> !voice || shizuku == ShizukuStatus.READY
        }
    }
}

/** How much is missing, in words. */
@Composable
internal fun setupSummary(missing: Int): String =
    if (missing > 0) pluralStringResource(R.plurals.setup_missing, missing, missing) else stringResource(R.string.setup_complete)

/** On the home page only while something is missing, for example Shizuku after a reboot. */
@Composable
internal fun SetupCard(
    missing: List<SetupStep>,
    setup: SetupState,
    shizuku: ShizukuStatus,
    modifier: Modifier,
    onText: () -> Unit,
    onChanged: () -> Unit,
) {
    val complete = missing.isEmpty()
    var shown by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(complete) {
        // Shizuku answers a moment after the app opens. And at the end the check stays to be seen.
        if (shown == complete) delay(SETTLE_MS)
        shown = !complete
    }
    AnimatedVisibility(
        visible = shown,
        enter = unfold,
        exit = fold,
    ) {
        Panel(modifier.centredOnOpening(expanded.takeIf { it })) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .rowShape()
                    .clickable { expanded = !expanded }
                    .rowPadding(),
            ) {
                StatusBadge(missing.size)
                Spacer(Modifier.width(Space.medium))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
                    Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        setupSummary(missing.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.run { if (complete) onSurfaceVariant else primary },
                    )
                }
                Chevron(expanded)
            }
            AnimatedVisibility(expanded && !complete, enter = unfold, exit = fold) {
                SetupSteps(missing, setup, shizuku, onText, onChanged)
            }
        }
    }
}

internal enum class SetupStep { MICROPHONE, NOTIFICATIONS, BATTERY, OVERLAY, CLAUDE, ASSISTANT, SHIZUKU }

/**
 * The given steps, each with a check or the button that takes care of it. [onText] switches to the
 * text chat, which works without Shizuku; null if that is what opens anyway.
 */
@Composable
internal fun SetupSteps(
    steps: List<SetupStep>,
    setup: SetupState,
    shizuku: ShizukuStatus,
    onText: (() -> Unit)?,
    onChanged: () -> Unit,
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(if (LocalInSection.current) 0.dp else Space.large)) {
        // Older Android versions show notifications without asking.
        val asked = steps.filter { it != SetupStep.NOTIFICATIONS || Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU }
        asked.forEach { step ->
            Entry {
                when (step) {
                    SetupStep.MICROPHONE -> MicrophoneRow(R.string.setup_mic_desc, setup.microphone, onChanged)
                    SetupStep.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val ask = rememberPermission(Manifest.permission.POST_NOTIFICATIONS) { onChanged() }
                        SetupRow(
                            R.drawable.ic_bell, R.string.setup_notifications, stringResource(R.string.setup_notifications_desc),
                            setup.notifications, R.string.grant, ask,
                        )
                    }
                    SetupStep.BATTERY -> SetupRow(
                        R.drawable.ic_battery, R.string.setup_battery, stringResource(R.string.setup_battery_desc),
                        setup.battery, R.string.open_settings,
                    ) {
                        context.open(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}")
                    }
                    SetupStep.CLAUDE -> SetupRow(
                        R.drawable.ic_chat, R.string.setup_claude, stringResource(R.string.setup_claude_desc),
                        setup.claudeInstalled, R.string.open_store,
                    ) { context.openStore(ClaudeLauncher.PACKAGE) }
                    SetupStep.ASSISTANT -> SetupRow(
                        R.drawable.ic_spark, R.string.setup_assistant,
                        stringResource(
                            if (setup.claudeIsAssistant == null) R.string.setup_assistant_unknown else R.string.setup_assistant_desc,
                        ),
                        setup.claudeIsAssistant == true, R.string.open_settings,
                    ) {
                        if (!context.open(Settings.ACTION_VOICE_INPUT_SETTINGS)) {
                            context.open(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                        }
                    }
                    SetupStep.SHIZUKU -> ShizukuRow(shizuku, onText)
                    SetupStep.OVERLAY -> SetupRow(
                        R.drawable.ic_layers, R.string.setup_overlay, stringResource(R.string.setup_overlay_desc),
                        setup.overlay, R.string.open_settings,
                    ) { context.open(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}") }
                }
            }
        }
    }
}

/** A check once everything is set up, otherwise the number of steps left. */
@Composable
private fun StatusBadge(missing: Int) {
    val scheme = MaterialTheme.colorScheme
    Swap(missing, alignment = Alignment.Center, change = ::pop) { left ->
        if (left == 0) {
            Badge(R.drawable.ic_check, size = 36)
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .border(2.dp, scheme.primary, CircleShape),
            ) {
                Text(left.toString(), style = MaterialTheme.typography.titleSmall, color = scheme.primary)
            }
        }
    }
}

/** Asks for the microphone. [why] says what it is for, or what doesn't work without it. */
@Composable
internal fun MicrophoneRow(@StringRes why: Int, granted: Boolean, onChanged: () -> Unit) {
    val ask = rememberPermission(Manifest.permission.RECORD_AUDIO) { onChanged() }
    SetupRow(R.drawable.ic_mic, R.string.setup_mic, stringResource(why), granted, R.string.grant, ask)
}

@Composable
internal fun SetupRow(
    @DrawableRes icon: Int,
    title: Int,
    description: String,
    done: Boolean,
    action: Int,
    onAction: () -> Unit,
) {
    LabelAndAction(
        { Label(stringResource(title), description, it, icon) },
        Modifier.enter(Entrance.SLIDE),
        below = textIsLarge() && !done, // The check has room beside any text.
    ) { place ->
        Swap(done, alignment = Alignment.CenterEnd, change = ::pop) {
            if (it) Badge(R.drawable.ic_check) else PillButton(stringResource(action), onAction, place)
        }
    }
}

@Composable
private fun ShizukuRow(status: ShizukuStatus, onText: (() -> Unit)?) {
    val context = LocalContext.current
    val description = when (status) {
        ShizukuStatus.NOT_INSTALLED -> R.string.shizuku_not_installed
        ShizukuStatus.NOT_RUNNING -> R.string.shizuku_not_running
        ShizukuStatus.UNSUPPORTED -> R.string.shizuku_unsupported
        ShizukuStatus.NO_PERMISSION -> R.string.shizuku_no_permission
        ShizukuStatus.READY -> R.string.shizuku_ready
    }
    val action = when (status) {
        ShizukuStatus.NOT_INSTALLED, ShizukuStatus.UNSUPPORTED -> R.string.open_store
        ShizukuStatus.NOT_RUNNING -> R.string.shizuku_open
        else -> R.string.grant
    }
    SetupRow(R.drawable.ic_bolt, R.string.setup_shizuku, stringResource(description), status == ShizukuStatus.READY, action) {
        when (status) {
            ShizukuStatus.NOT_INSTALLED, ShizukuStatus.UNSUPPORTED ->
                context.openStore(ShizukuBridge.MANAGER_PACKAGE)
            ShizukuStatus.NOT_RUNNING -> ShizukuBridge.openManager(context)
            ShizukuStatus.NO_PERMISSION -> if (!ShizukuBridge.requestPermission()) {
                Toast.makeText(context, R.string.shizuku_grant_in_app, Toast.LENGTH_LONG).show()
                ShizukuBridge.openManager(context)
            }
            ShizukuStatus.READY -> Unit
        }
    }
    if (status != ShizukuStatus.NOT_INSTALLED && status != ShizukuStatus.NOT_RUNNING) return

    var guided by rememberSaveable { mutableStateOf(false) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.small),
        verticalArrangement = Arrangement.spacedBy(Space.small),
    ) {
        if (shizukuStepsAvailable) {
            PillButton(stringResource(if (guided) R.string.shizuku_steps_hide else R.string.shizuku_steps), { guided = !guided })
        }
        if (onText != null) {
            val settled = stringResource(
                R.string.shizuku_text_done, stringResource(R.string.tab_settings), stringResource(R.string.group_opening),
            )
            PillButton(stringResource(R.string.shizuku_text_instead), {
                onText()
                Toast.makeText(context, settled, Toast.LENGTH_LONG).show()
            })
        }
    }
    if (shizukuStepsAvailable) {
        AnimatedVisibility(guided, enter = unfold, exit = fold) { ShizukuSteps(installed = status == ShizukuStatus.NOT_RUNNING) }
    }
}
