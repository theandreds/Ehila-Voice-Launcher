package io.github.serifdrms.heyclaude.ui

import android.Manifest
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.LaunchMethod
import io.github.serifdrms.heyclaude.launch.LaunchResult
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.service.ErrorReason
import io.github.serifdrms.heyclaude.service.ListenerService
import io.github.serifdrms.heyclaude.service.ListenerState
import io.github.serifdrms.heyclaude.service.ListenerStatus
import io.github.serifdrms.heyclaude.service.WakeEvent
import io.github.serifdrms.heyclaude.shizuku.ShizukuStatus
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The microphone with its light, what the app is doing, car mode, and what is missing if anything is. */
@Composable
internal fun HomePage(
    status: ListenerStatus,
    phrase: String,
    loudness: State<Float>,
    setup: SetupState,
    shizuku: ShizukuStatus,
    method: LaunchMethod,
    carMode: Boolean,
    onCarMode: (Boolean) -> Unit,
    onSetupChanged: () -> Unit,
) {
    val context = LocalContext.current
    val event by ListenerState.lastEvent.collectAsStateWithLifecycle()
    val running = status.isActive

    // "Heard you" stays for a moment after each activation that happens while this page is open.
    var seen by remember { mutableLongStateOf(ListenerState.lastEvent.value?.timeMillis ?: 0L) }
    var heard by remember { mutableStateOf(false) }
    LaunchedEffect(event?.timeMillis) {
        val time = event?.timeMillis ?: return@LaunchedEffect
        if (time == seen) return@LaunchedEffect
        seen = time
        heard = true
        delay(4_000)
        heard = false
    }

    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onSetupChanged()
        if (granted) ListenerService.start(context)
    }
    val (title, detail) = when {
        heard && running -> stringResource(R.string.heard_title) to resultText(event?.result, event?.command)
        else -> statusTexts(status, phrase)
    }
    val hint = stringResource(if (running) R.string.orb_stop else R.string.orb_start)

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.app_name),
            style = appNameStyle(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp)
                .handover(shown = { if (it.named) 1f else 0f }) { handover, bounds -> handover.title = bounds },
        )
        val microphoneButton = @Composable {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.mark(LocalTourMarks.current, TourStop.MICROPHONE)) {
                Orb(
                    state = when {
                        !running -> OrbState.OFF
                        heard -> OrbState.HEARD
                        status == ListenerStatus.Listening -> OrbState.LISTENING
                        else -> OrbState.PAUSED
                    },
                    loudness = loudness,
                    actionLabel = hint,
                ) {
                    when {
                        running -> ListenerService.stopByUser(context)
                        setup.microphone -> ListenerService.start(context)
                        else -> microphone.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            }
        }
        val words = @Composable {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedContent(
                    targetState = title to detail,
                    transitionSpec = {
                        (fadeIn(tween(350, 80)) + slideInVertically(tween(350, 80)) { it / 5 }) togetherWith fadeOut(tween(140))
                    },
                    contentAlignment = Alignment.Center,
                    label = "status",
                    modifier = Modifier.appear(2),
                ) { (shownTitle, shownDetail) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(shownTitle, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            shownDetail,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    hint,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.appear(3),
                )
                Spacer(Modifier.height(4.dp))
            }
        }
        if (calmStyle) {
            Spacer(Modifier.height(36.dp))
            words()
            Spacer(Modifier.height(28.dp))
            microphoneButton()
        } else {
            microphoneButton()
            words()
        }
    }
    val driving by ListenerState.driving.collectAsStateWithLifecycle()
    CarCard(
        on = carMode || driving,
        description = stringResource(
            when {
                carMode -> R.string.car_on_desc
                driving -> R.string.car_notification_text
                else -> R.string.car_desc
            },
        ),
        modifier = Modifier
            .mark(LocalTourMarks.current, TourStop.CAR)
            .findable(Option.CAR)
            .appear(4),
    ) {
        if (!it && driving) context.startService(ListenerService.skipCarIntent(context))
        onCarMode(it)
    }
    // Only worth a card when Claude didn't open the way it should.
    AnimatedVisibility(
        visible = !heard && event?.result in Problems,
        enter = fadeIn(tween(350)) + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
    ) {
        event?.let { LastEvent(it) }
    }
    SetupCard(
        missingSteps(setup, shizuku, method), setup, shizuku,
        Modifier
            .mark(LocalTourMarks.current, TourStop.SETUP)
            .appear(5),
        onSetupChanged,
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) { PrivacyNote(Modifier.appear(6)) }
}

/** What to say about [status]: a title and one line below it. */
@Composable
private fun statusTexts(status: ListenerStatus, phrase: String): Pair<String, String> {
    val (title, detail) = when (status) {
        ListenerStatus.Stopped -> R.string.status_stopped to R.string.status_stopped_desc
        ListenerStatus.Starting -> R.string.test_wait to R.string.status_listening_desc
        ListenerStatus.Listening -> R.string.status_listening to R.string.status_listening_desc
        ListenerStatus.PausedLocked -> R.string.status_paused to R.string.status_paused_locked
        ListenerStatus.PausedCooldown -> R.string.status_paused to R.string.status_paused_cooldown
        ListenerStatus.PausedMicBusy -> R.string.status_paused to R.string.status_paused_mic_busy
        ListenerStatus.PausedHours -> R.string.status_paused to R.string.status_paused_hours
        ListenerStatus.PausedIdle -> R.string.status_paused to R.string.status_paused_idle
        is ListenerStatus.Error -> R.string.status_error to when (status.reason) {
            ErrorReason.MODELS -> R.string.status_error_models
            ErrorReason.MICROPHONE -> R.string.status_error_mic
            ErrorReason.PERMISSION -> R.string.status_error_permission
        }
    }
    val cause = (status as? ListenerStatus.Error)?.detail?.let { "\n$it" }.orEmpty()
    return stringResource(title) to stringResource(detail, phrase) + cause
}

@Composable
private fun LastEvent(event: WakeEvent) {
    val context = LocalContext.current
    val time = remember(event.timeMillis) { DateFormat.getTimeFormat(context).format(Date(event.timeMillis)) }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Badge(R.drawable.ic_check, size = 36)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    stringResource(R.string.event_heard, time, (event.score * 100).roundToInt()),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(resultText(event.result, event.command), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Outcomes that deserve a word of explanation on the home page. */
private val Problems = setOf(
    LaunchResult.OPENED_TEXT, LaunchResult.FAILED, LaunchResult.COMMAND_NO_APP, LaunchResult.COMMAND_NOT_ALLOWED,
)

@Composable
internal fun resultText(result: LaunchResult?, command: VoiceCommand? = null): String = stringResource(
    when (result) {
        null -> command?.texts?.opening ?: R.string.result_opening
        LaunchResult.OPENED_VOICE -> R.string.result_voice
        LaunchResult.OPENED_TEXT -> R.string.result_text
        LaunchResult.WAITING_FOR_UNLOCK -> command?.texts?.waiting ?: R.string.result_waiting
        LaunchResult.NOT_UNLOCKED -> R.string.result_not_unlocked
        LaunchResult.FAILED -> R.string.result_failed
        LaunchResult.COMMAND_DONE -> command?.texts?.done ?: R.string.result_opening
        LaunchResult.COMMAND_ALREADY -> R.string.home_already
        LaunchResult.COMMAND_NO_APP -> R.string.command_no_app
        LaunchResult.COMMAND_NOT_ALLOWED -> R.string.command_not_allowed
    },
)
