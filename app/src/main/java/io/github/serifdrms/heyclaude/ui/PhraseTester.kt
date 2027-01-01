package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.service.ListenerService
import io.github.serifdrms.heyclaude.service.ListenerState
import io.github.serifdrms.heyclaude.service.ListenerStatus
import io.github.serifdrms.heyclaude.service.PhraseTest
import io.github.serifdrms.heyclaude.settings.AppSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val READY_WAIT_MS = 6_000L
private const val SPEAK_MS = 5_000L

private enum class TestStep { IDLE, PREPARING, SPEAK, RECOGNISED, CLOSE, MISSED, UNAVAILABLE }

/** Lets the user say the phrase once and says plainly whether it was recognised. [start] begins without a further tap. */
@Composable
internal fun PhraseTester(phrase: String, enabled: Boolean, start: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(TestStep.IDLE) }
    val busy = step == TestStep.PREPARING || step == TestStep.SPEAK

    fun run() {
        if (busy) return
        step = TestStep.PREPARING
        scope.launch {
            val test = PhraseTest()
            val wasRunning = ListenerState.status.value.isActive
            ListenerState.test = test
            try {
                // A trial also works outside the chosen hours.
                if (wasRunning) ListenerService.recheck(context) else ListenerService.startForTest(context)
                val ready = withTimeoutOrNull(READY_WAIT_MS) {
                    ListenerState.status.first { it == ListenerStatus.Listening }
                } != null
                if (!ready) {
                    step = TestStep.UNAVAILABLE
                    return@launch
                }
                step = TestStep.SPEAK
                withTimeoutOrNull(SPEAK_MS) { while (!test.recognised) delay(60) }
                val settings = AppSettings(context)
                val limit = settings.listeningThreshold(settings.carMode || ListenerState.driving.value)
                step = when {
                    test.recognised -> TestStep.RECOGNISED
                    test.peak >= limit * 0.75f -> TestStep.CLOSE
                    else -> TestStep.MISSED
                }
            } finally {
                ListenerState.endTest()
                if (wasRunning) ListenerService.recheck(context) else ListenerService.stopAfterTest(context)
            }
        }
    }

    LaunchedEffect(Unit) { if (start && enabled) run() }

    AnimatedContent(
        targetState = step,
        transitionSpec = {
            (fadeIn(tween(Pace.CHANGE, 60)) + slideInVertically(tween(Pace.CHANGE, 60)) { it / 6 }) togetherWith fadeOut(tween(Pace.LEAVE))
        },
        label = "test",
    ) { shown ->
        val (title, text) = when (shown) {
            TestStep.IDLE -> R.string.test_title to R.string.test_desc
            TestStep.PREPARING -> R.string.test_wait to R.string.test_desc
            TestStep.SPEAK -> R.string.test_say to R.string.test_desc
            TestStep.RECOGNISED -> R.string.test_good to R.string.test_good_desc
            TestStep.CLOSE -> R.string.test_close to R.string.test_close_desc
            TestStep.MISSED -> R.string.test_miss to R.string.test_miss_desc
            TestStep.UNAVAILABLE -> R.string.test_busy to R.string.test_busy_desc
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            when (shown) {
                TestStep.RECOGNISED -> Badge(R.drawable.ic_check, size = 40)
                TestStep.CLOSE -> SettingIcon(R.drawable.ic_waves)
                TestStep.MISSED, TestStep.UNAVAILABLE -> SettingIcon(R.drawable.ic_mic_off)
                else -> SettingIcon(R.drawable.ic_mic)
            }
            Spacer(Modifier.width(Space.medium))
            Label(
                if (shown == TestStep.SPEAK) stringResource(title, phrase) else stringResource(title),
                stringResource(text),
                Modifier.weight(1f),
            )
        }
    }
    AnimatedVisibility(step == TestStep.SPEAK, enter = unfold, exit = fold) {
        val loudness = ListenerState.loudness.collectAsStateWithLifecycle()
        Meter(R.string.train_level) { loudness.value }
    }
    PillButton(
        stringResource(if (step == TestStep.IDLE || busy) R.string.test_start else R.string.test_again),
        { run() },
        Modifier.fillMaxWidth(),
        enabled = enabled && !busy,
    )
}
