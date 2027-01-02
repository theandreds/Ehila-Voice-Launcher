package io.github.serifdrms.heyclaude.ui

import android.Manifest
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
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
import kotlinx.coroutines.delay

/** The microphone with its light and the sensitivity, what the app is doing, car mode, and what is missing if anything is. */
@Composable
internal fun ColumnScope.HomePage(
    status: ListenerStatus,
    phrase: String,
    loudness: State<Float>,
    setup: SetupState,
    shizuku: ShizukuStatus,
    method: LaunchMethod,
    carMode: Boolean,
    onCarMode: (Boolean) -> Unit,
    threshold: Float,
    stops: List<Float>,
    recommended: Float,
    onThreshold: (Float) -> Unit,
    onText: () -> Unit,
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

    // Car mode was tapped, but has to wait for the microphone to be allowed.
    var carWaits by remember { mutableStateOf(false) }
    val askMicrophone = rememberPermission(Manifest.permission.RECORD_AUDIO) { granted ->
        onSetupChanged()
        if (granted) {
            if (carWaits) onCarMode(true)
            ListenerService.start(context)
        }
    }
    val (title, detail) = when {
        heard && running -> stringResource(R.string.heard_title) to resultText(event?.result, event?.command)
        else -> statusTexts(status, phrase)
    }
    val hint = stringResource(if (running) R.string.orb_stop else R.string.orb_start)

    val driving by ListenerState.driving.collectAsStateWithLifecycle()
    val reach = remember { Reach() }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Wordmark(
            Modifier
                .handover(shown = { if (it.named) 1f else 0f }) { handover, bounds -> handover.title = bounds }
                .enter(Entrance.RISE, returning = true),
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .widthIn(max = roomForOrb())
                .mark(LocalTourMarks.current, TourStop.MICROPHONE),
        ) {
            Orb(
                state = when {
                    !running -> OrbState.OFF
                    heard -> OrbState.HEARD
                    status == ListenerStatus.Listening -> OrbState.LISTENING
                    else -> OrbState.PAUSED
                },
                loudness = loudness,
                actionLabel = hint,
                reach = reach,
            ) {
                when {
                    running -> ListenerService.stopByUser(context)
                    setup.microphone -> ListenerService.start(context)
                    else -> {
                        carWaits = false
                        askMicrophone()
                    }
                }
            }
        }
        Sensitivity(
            threshold, stops, recommended, carMode = carMode || driving, reach,
            Modifier
                .findable(Option.SENSITIVITY)
                .enter(Entrance.RISE, 1),
            onThreshold,
        )
        Spacer(Modifier.height(Space.large))
        AnimatedContent(
            targetState = title to detail,
            transitionSpec = {
                (fadeIn(tween(Pace.CHANGE, 80)) + slideInVertically(tween(Pace.CHANGE, 80)) { it / 5 }) togetherWith fadeOut(tween(Pace.LEAVE))
            },
            contentAlignment = Alignment.Center,
            label = "status",
            modifier = Modifier.enter(Entrance.RISE, 2),
        ) { (shownTitle, shownDetail) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(shownTitle, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
                Spacer(Modifier.height(Space.small))
                Text(
                    shownDetail,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(Space.small))
    }
    CarButton(
        on = carMode || driving,
        description = stringResource(
            when {
                carMode && !running -> R.string.orb_start
                carMode -> R.string.car_on_desc
                driving -> R.string.car_notification_text
                else -> R.string.car_desc
            },
        ),
        modifier = Modifier
            .mark(LocalTourMarks.current, TourStop.CAR)
            .findable(Option.CAR),
    ) {
        when {
            !it -> {
                if (driving) context.startService(ListenerService.skipCarIntent(context))
                onCarMode(false)
            }
            // It is switched on to be heard, so it also starts listening.
            running || setup.microphone -> {
                onCarMode(true)
                if (!running) ListenerService.start(context)
            }
            else -> {
                carWaits = true
                askMicrophone()
            }
        }
    }
    // Only worth a card when Claude didn't open the way it should.
    AnimatedVisibility(
        visible = !heard && event?.result in Problems,
        enter = unfold,
        exit = fold,
    ) {
        event?.let { LastEvent(it) }
    }
    SetupCard(
        missingSteps(setup, shizuku, method), setup, shizuku,
        Modifier
            .mark(LocalTourMarks.current, TourStop.SETUP)
            .appear(5),
        onText,
        onSetupChanged,
    )
    // At the very bottom, just above the navigation.
    Spacer(Modifier.weight(1f))
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .outset(bottom = Space.medium),
    ) { PrivacyNote(Modifier.enter(Entrance.RISE, 5)) }
}

/**
 * How large the microphone's square may be so that everything down to the privacy note stays clear
 * of the navigation. The text takes more room when it
 * is set larger.
 */
@Composable
private fun roomForOrb(): Dp {
    val density = LocalDensity.current
    val bars = WindowInsets.systemBars
    val window = LocalWindowInfo.current.containerSize.height
    return with(density) {
        val free = (window - bars.getTop(this) - bars.getBottom(this)).toDp() - PILL_ROOM - Space.large
        (free - REST - TEXT * (fontScale - 1f)).coerceIn(220.dp, 380.dp)
    }
}

/** What the home page needs besides the microphone, and how much of that is text. */
private val REST = 356.dp
private val TEXT = 190.dp

/** What to say about [status]: a title and one line below it. */
@Composable
private fun statusTexts(status: ListenerStatus, phrase: String): Pair<String, String> {
    val (title, detail) = when (status) {
        ListenerStatus.Stopped -> R.string.status_stopped to R.string.orb_start
        ListenerStatus.Starting -> R.string.test_wait to R.string.status_listening_desc
        ListenerStatus.Listening -> R.string.status_listening to R.string.status_listening_desc
        is ListenerStatus.Paused -> R.string.status_paused to status.reason
        is ListenerStatus.Error -> R.string.status_error to when (status.reason) {
            ErrorReason.MODELS -> R.string.status_error_models
            ErrorReason.MICROPHONE -> R.string.status_error_mic
            ErrorReason.PERMISSION -> R.string.status_error_permission
        }
    }
    return stringResource(title) to stringResource(detail, phrase)
}

@Composable
private fun LastEvent(event: WakeEvent) {
    val context = LocalContext.current
    val time = remember(event.timeMillis) { DateFormat.getTimeFormat(context).format(Date(event.timeMillis)) }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Badge(R.drawable.ic_check, size = 36)
            Spacer(Modifier.width(Space.medium))
            Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
                Text(
                    stringResource(R.string.event_heard, time),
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
internal fun resultText(result: LaunchResult?, command: VoiceCommand? = null): String {
    val app = command?.ownApp()
    val texts = command?.textsFor(app)
    return stringResource(resultTextId(result, texts), app?.subject.orEmpty())
}

@StringRes
private fun resultTextId(result: LaunchResult?, texts: CommandTexts?): Int =
    when (result) {
        null -> texts?.opening ?: R.string.result_opening
        LaunchResult.OPENED_VOICE -> R.string.result_voice
        LaunchResult.OPENED_TEXT -> R.string.result_text
        LaunchResult.WAITING_FOR_UNLOCK -> texts?.waiting ?: R.string.result_waiting
        LaunchResult.NOT_UNLOCKED -> R.string.result_not_unlocked
        LaunchResult.FAILED -> R.string.result_failed
        LaunchResult.COMMAND_DONE -> texts?.done ?: R.string.result_opening
        LaunchResult.COMMAND_ALREADY -> R.string.home_already
        LaunchResult.COMMAND_NO_APP -> R.string.command_no_app
        LaunchResult.COMMAND_NOT_ALLOWED -> R.string.command_not_allowed
    }
