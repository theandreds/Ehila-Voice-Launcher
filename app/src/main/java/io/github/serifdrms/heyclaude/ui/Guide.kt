package io.github.serifdrms.heyclaude.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.LaunchMethod
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge
import io.github.serifdrms.heyclaude.wakeword.ModelCatalog
import io.github.serifdrms.heyclaude.wakeword.PersonalStore

internal enum class GuideStep { WELCOME, HEARING, OPENING, PHRASE, LOOK, READY }

/** The first start: permissions, how Claude opens, the user's own voice and the look, one at a time. */
@Composable
internal fun Guide(
    step: GuideStep,
    onStep: (GuideStep) -> Unit,
    onTrain: () -> Unit,
    onSkip: () -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val handover = LocalHandover.current
    val settings = remember { AppSettings(context) }
    val shizuku by ShizukuBridge.status.collectAsStateWithLifecycle()
    val loudness = rememberSmoothLoudness()
    var setup by remember { mutableStateOf(readSetup(context)) }
    var method by remember { mutableStateOf(settings.launchMethod) }
    // Read once per visit: training leaves this screen and comes back to it.
    val trained = remember { PersonalStore(context).list().firstOrNull { it.id == settings.activePhrase }?.phrase }
    val phrase = trained ?: ModelCatalog.wakeWords.first().phrase

    LifecycleResumeEffect(Unit) {
        setup = readSetup(context)
        ShizukuBridge.refresh()
        onPauseOrDispose { }
    }
    val onSetupChanged = { setup = readSetup(context) }
    SideEffect { handover.bright = step == GuideStep.WELCOME }

    fun move(by: Int) = GuideStep.entries.getOrNull(step.ordinal + by)?.let(onStep) ?: Unit
    BackHandler(enabled = step != GuideStep.WELCOME) { move(-1) }

    var leaving by rememberSaveable { mutableStateOf(false) }
    if (leaving) SkipDialog(R.string.skip_guide, onSkip, onStay = { leaving = false })

    val home = animateFloatAsState(if (step == GuideStep.WELCOME || step == GuideStep.READY) 1f else 0f, tween(700), label = "light")
    Box(Modifier.fillMaxSize()) {
        LavaLight(
            loudness = { loudness.value },
            quiet = true,
            microphone = Lamp(1f) { handover.orb?.center },
            home = { home.value },
            shown = { 1f - home.value * (1f - handover.progress) },
        )
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = Space.large, end = Space.large, top = Space.small, bottom = Space.large),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp).padding(start = Space.small)) {
                Wordmark(Modifier.handover(shown = { if (it.named) 1f else 0f }) { place, bounds -> place.title = bounds })
                Spacer(Modifier.weight(1f))
                AnimatedVisibility(
                    step != GuideStep.READY,
                    Modifier.appear(3),
                    enter = fadeIn(tween(Pace.CHANGE)),
                    exit = fadeOut(tween(Pace.LEAVE)),
                ) {
                    TextButton(
                        onClick = { leaving = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onBackground),
                    ) { Text(stringResource(R.string.guide_skip)) }
                }
            }
            MeterBar(
                step.ordinal / GuideStep.entries.lastIndex.toFloat(),
                Modifier
                    .padding(top = Space.small)
                    .appear(0),
            )
            AnimatedContent(
                targetState = step,
                transitionSpec = { slide(forward = targetState >= initialState) },
                label = "guide",
                modifier = Modifier.weight(1f),
            ) { shown ->
                Column(
                    // The last page is short, so it sits in the middle.
                    verticalArrangement = Arrangement.spacedBy(
                        Space.large, if (shown == GuideStep.READY) Alignment.CenterVertically else Alignment.Top,
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = Space.large),
                ) {
                    when (shown) {
                        GuideStep.WELCOME -> Welcome(loudness, onNext = { move(1) })
                        GuideStep.HEARING -> Step(R.string.guide_hearing, R.string.guide_hearing_text) {
                            Panel {
                                SetupSteps(
                                    listOf(SetupStep.MICROPHONE, SetupStep.NOTIFICATIONS, SetupStep.BATTERY, SetupStep.OVERLAY),
                                    setup, shizuku, onText = null, onSetupChanged,
                                )
                            }
                        }
                        GuideStep.OPENING -> Step(R.string.guide_opening, R.string.guide_opening_text) {
                            Panel {
                                LaunchMethodChoice(method, stringResource(R.string.launch_voice_desc)) {
                                    method = it
                                    settings.launchMethod = it
                                }
                                Hairline()
                                SetupSteps(
                                    if (method == LaunchMethod.ASSIST_KEY) {
                                        listOf(SetupStep.CLAUDE, SetupStep.ASSISTANT, SetupStep.SHIZUKU)
                                    } else {
                                        listOf(SetupStep.CLAUDE)
                                    },
                                    setup, shizuku,
                                    onText = {
                                        method = LaunchMethod.ASSIST_INTENT
                                        settings.launchMethod = LaunchMethod.ASSIST_INTENT
                                    },
                                    onSetupChanged,
                                )
                            }
                        }
                        GuideStep.PHRASE -> Step(R.string.guide_phrase, R.string.guide_phrase_text) {
                            PhraseCard(phrase, trained != null, setup.microphone, onTrain, onSetupChanged)
                        }
                        GuideStep.LOOK -> Step(R.string.guide_look, R.string.guide_look_text) { LookPanel() }
                        GuideStep.READY -> Ready(phrase, trained != null, method, setup.microphone, loudness, onDone)
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(top = Space.small)
                    .appear(3),
            ) {
                AnimatedVisibility(
                    step != GuideStep.WELCOME,
                    enter = expandHorizontally(settle()) + fadeIn(tween(Pace.CHANGE)),
                    exit = shrinkHorizontally(settle()) + fadeOut(tween(Pace.LEAVE)),
                ) { PillButton(stringResource(R.string.back), { move(-1) }, Modifier.padding(end = Space.small)) }
                PillButton(
                    stringResource(
                        when {
                            step == GuideStep.WELCOME -> R.string.guide_start
                            step != GuideStep.READY -> R.string.next
                            setup.microphone -> R.string.guide_finish
                            else -> R.string.guide_finish_open
                        },
                    ),
                    { if (step == GuideStep.READY) onDone() else move(1) },
                    Modifier.weight(1f),
                    main = true,
                )
            }
        }
    }
}

@Composable
private fun Welcome(loudness: State<Float>, onNext: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Orb(OrbState.LISTENING, loudness, stringResource(R.string.guide_start), onClick = onNext)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.appear(1)) {
            Text(
                stringResource(R.string.guide_welcome),
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.guide_welcome_text),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Space.small, bottom = Space.large),
            )
        }
        PrivacyNote(Modifier.appear(2))
    }
}

/** The phrase in use, and the offer to teach it the user's own voice. */
@Composable
private fun PhraseCard(phrase: String, trained: Boolean, mayTrain: Boolean, onTrain: () -> Unit, onSetupChanged: () -> Unit) {
    Panel {
        Label(
            phrase,
            stringResource(if (trained) R.string.phrase_personal_desc else R.string.phrase_bundled_desc),
            icon = if (trained) R.drawable.ic_check else R.drawable.ic_waves,
        )
        PillButton(
            stringResource(R.string.train_open),
            onTrain,
            Modifier.fillMaxWidth(),
            enabled = mayTrain,
            icon = R.drawable.ic_mic,
        )
        if (!mayTrain) MicrophoneRow(R.string.status_error_permission, false, onSetupChanged)
    }
}

/** The end: the light with a check, the phrase to say, and what has been chosen. */
@Composable
private fun Ready(
    phrase: String,
    trained: Boolean,
    method: LaunchMethod,
    microphone: Boolean,
    loudness: State<Float>,
    onDone: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.size(230.dp)) {
            Orb(
                if (microphone) OrbState.HEARD else OrbState.OFF,
                loudness,
                stringResource(if (microphone) R.string.guide_finish else R.string.guide_finish_open),
                onClick = onDone,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.appear(1)) {
            Text(
                stringResource(if (microphone) R.string.guide_ready else R.string.guide_ready_almost),
                style = MaterialTheme.typography.displaySmall,
                textAlign = TextAlign.Center,
            )
            Text(
                if (microphone) stringResource(R.string.guide_ready_text, phrase) else stringResource(R.string.guide_ready_no_mic),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(start = Space.small, end = Space.small, top = Space.small),
            )
        }
    }
    val voice = method == LaunchMethod.ASSIST_KEY
    Panel(Modifier.appear(3)) {
        Label(
            phrase,
            stringResource(if (trained) R.string.phrase_personal_desc else R.string.phrase_bundled_desc),
            icon = R.drawable.ic_waves,
        )
        Label(
            stringResource(if (voice) R.string.launch_voice else R.string.launch_text),
            stringResource(if (voice) R.string.launch_voice_desc else R.string.launch_text_desc),
            icon = if (voice) R.drawable.ic_mic else R.drawable.ic_chat,
        )
        Label(stringResource(R.string.about_privacy), stringResource(R.string.privacy_short), icon = R.drawable.ic_lock)
    }
}

/** The heading of a step and, a moment later, the card with what there is to do. */
@Composable
private fun Step(@StringRes title: Int, @StringRes text: Int, content: @Composable () -> Unit) {
    Heading(stringResource(title), stringResource(text), Modifier.appear(1))
    Box(Modifier.appear(2)) { content() }
}
