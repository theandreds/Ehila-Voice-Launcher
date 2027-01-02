package io.github.serifdrms.heyclaude.ui

import android.os.Process
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.audio.ClipRecorder
import io.github.serifdrms.heyclaude.audio.ReadingGuide
import io.github.serifdrms.heyclaude.audio.SpeechTake
import io.github.serifdrms.heyclaude.audio.loudness
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.launch.VoiceCommands
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.settings.OwnApp
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import io.github.serifdrms.heyclaude.wakeword.PersonalStore
import io.github.serifdrms.heyclaude.wakeword.PersonalTrainer
import io.github.serifdrms.heyclaude.wakeword.PhraseSample
import io.github.serifdrms.heyclaude.wakeword.SampleCheck
import io.github.serifdrms.heyclaude.wakeword.TrainingQuality
import io.github.serifdrms.heyclaude.wakeword.TrainingResult
import io.github.serifdrms.heyclaude.wakeword.WakeWordEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SAMPLES = 5
private const val LEAST_READING_MS = 6_000
private const val READING_PAUSE_MS = 1_200

/** In the first part of the text somebody who stops has more likely lost the line than finished. */
private const val EARLY_PAUSE_MS = 2_500
private const val EARLY = 0.6f
private const val GIVE_UP_MS = 9_000

/** One saying of the phrase, up to the pause after it. */
private fun phraseTake() = SpeechTake(leastVoiceMs = 480, pauseMs = 640, longestMs = 4_000)

/** A whole reading. The pauses between sentences are shorter than the one at the end. */
private fun readingTake() = SpeechTake(leastVoiceMs = LEAST_READING_MS, pauseMs = EARLY_PAUSE_MS, longestMs = 40_000)

/** Goes through the texts in random order; none comes back before all the others had their turn. */
private object Readings {
    private var left = emptyList<Int>()

    fun next(count: Int): Int {
        if (left.isEmpty()) left = (0 until count).shuffled()
        return left.first().also { left = left.drop(1) }
    }
}

/** What is on the page. Learning follows the reading by itself, so both count as the same [number]. */
private enum class Step(val number: Int) { PHRASE(1), SAMPLES(2), ORDINARY(3), LEARNING(3), RESULT(4) }
/** Learning comes in steps; the picture of it takes its time and glides over them. */
private const val GATHERING_STIFFNESS = 12f
private const val GATHERED_MS = 1_100L

/** Just above where Android would move the work to its slowest processor cores. */
private const val LOW_PRIORITY = Process.THREAD_PRIORITY_BACKGROUND - 1

private enum class Activity { IDLE, LISTENING, WORKING }

/**
 * Teaches the app a phrase in the user's voice: name it, say it five times, then talk normally.
 * With [newApp], saving also creates the [command], which opens that app; leaving creates nothing.
 * [startsListening] says what [onDone] does once it is saved, for the name of the button.
 */
@Composable
internal fun TrainScreen(
    command: VoiceCommand?, newApp: OwnApp?, startsListening: Boolean, onDone: (saved: Boolean) -> Unit,
) {
    val proposal = if (command != null) {
        val app = newApp ?: command.ownApp()
        stringResource(command.textsFor(app).phrase, app?.subject.orEmpty())
    } else {
        "Hey Claude"
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(Step.PHRASE) }
    var phrase by remember { mutableStateOf(proposal) }
    val samples = remember { mutableStateListOf<PhraseSample>() }
    var result by remember { mutableStateOf<TrainingResult?>(null) }
    var activity by remember { mutableStateOf(Activity.IDLE) }
    var level by remember { mutableFloatStateOf(0f) }
    var progress by remember { mutableFloatStateOf(0f) }
    var learnedPart by remember { mutableFloatStateOf(0f) }
    var readUpTo by remember { mutableFloatStateOf(0f) }
    val smoothLevel = rememberFollowing(remember { snapshotFlow { level } }, dampingRatio = 0.8f, stiffness = Spring.StiffnessLow)
    var problem by remember { mutableStateOf<Int?>(null) }

    val texts = stringArrayResource(R.array.train_ordinary_texts)
    var reading by rememberSaveable { mutableIntStateOf(Readings.next(texts.size)) }
    var listening by remember { mutableStateOf<Job?>(null) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(samples.size) {
        if (samples.isNotEmpty()) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    /**
     * Feeds what is said to [take] and hands over what it cuts out, until [finish] returns false.
     * [onChunk] is called all the while, and [after] once the microphone is closed.
     */
    fun listen(take: SpeechTake, onChunk: () -> Unit = {}, after: suspend () -> Unit = {}, finish: (ShortArray) -> Boolean) {
        if (activity != Activity.IDLE) return
        activity = Activity.LISTENING
        problem = null
        listening = scope.launch {
            try {
                ClipRecorder.listen(context) { chunk ->
                    val clip = take.add(chunk)
                    level = loudness(chunk)
                    onChunk()
                    when {
                        clip != null -> {
                            activity = Activity.WORKING
                            finish(clip).also { activity = Activity.LISTENING }
                        }
                        take.quietMs >= GIVE_UP_MS -> {
                            problem = R.string.train_error_quiet
                            false
                        }
                        else -> true
                    }
                }
                after()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = R.string.train_error_mic
            } finally {
                activity = Activity.IDLE
                level = 0f
                progress = 0f
                readUpTo = 0f
                // Stopped while learning: the text has to be read again.
                if (step == Step.LEARNING) step = Step.ORDINARY
            }
        }
    }

    /** All five in one go; one that isn't usable is simply said again. */
    fun recordSamples() = listen(phraseTake()) { clip ->
        val features = WakeWordEngine.withExtractor(context) { it.embed(clip) }
        if (step != Step.SAMPLES) return@listen false // Gone back in the meantime.
        problem = when (val check = PersonalTrainer.check(clip, features, ignoreMs = 0)) {
            is SampleCheck.Ok -> {
                samples.add(check.sample)
                null
            }
            SampleCheck.TooQuiet -> R.string.train_error_quiet
            SampleCheck.TooShort -> R.string.train_error_short
            SampleCheck.TooLong -> R.string.train_error_long
        }
        if (samples.size >= SAMPLES) step = Step.ORDINARY
        samples.size < SAMPLES
    }

    fun recordReading() {
        val recorded = samples.toList()
        val name = phrase.trim()
        val take = readingTake()
        val guide = ReadingGuide(texts[reading])
        fun follow() {
            guide.follow(take.voiceMs, take.quietMs)
            progress = guide.progress
            readUpTo = guide.spot
            take.pauseMs = if (progress < EARLY) EARLY_PAUSE_MS else READING_PAUSE_MS
        }
        var heard: ShortArray? = null
        suspend fun learn() {
            val clip = heard ?: return
            activity = Activity.WORKING
            level = 0f
            progress = 1f
            readUpTo = texts[reading].length.toFloat()
            learnedPart = 0f
            step = Step.LEARNING
            val learned = withContext(Dispatchers.Default) { behindThePicture {
                val features = WakeWordEngine.withExtractor(context) { it.embed(clip) }
                // The first second still contains the extractor's padding.
                val trained = PersonalTrainer.train(name, recorded, features.copyOfRange(12, features.size))
                val model = WakeWordEngine.withMusic(context, trained.model, recorded, clip) {
                    ensureActive() // Gone back in the meantime.
                    learnedPart = it
                }
                TrainingResult(model, trained.quality)
            } }
            learnedPart = 1f
            if (!withoutMotion()) delay(GATHERED_MS) // Until the picture has come to its end, too.
            result = learned
            step = Step.RESULT
        }
        listen(take, ::follow, ::learn) { clip ->
            heard = clip
            false
        }
    }

    fun restart() {
        reading = Readings.next(texts.size)
        samples.clear()
        result = null
        problem = null
        step = Step.PHRASE
    }

    /** One step back, without what was recorded in that step, and from the first one out of here. */
    fun goBack() {
        listening?.cancel()
        problem = null
        when (step) {
            Step.PHRASE -> onDone(false)
            Step.SAMPLES, Step.ORDINARY -> {
                samples.clear()
                step = if (step == Step.ORDINARY) Step.SAMPLES else Step.PHRASE
            }
            Step.LEARNING, Step.RESULT -> step = Step.ORDINARY
        }
    }

    var leaving by remember { mutableStateOf(false) }
    // The first step leads out of here, the others to the step before.
    val leadsOut = step == Step.PHRASE
    val onBack = {
        // Asks whenever something would be lost. A new command is not saved anywhere yet.
        if (if (leadsOut) newApp == null && phrase == proposal else samples.isEmpty()) {
            goBack()
        } else {
            // Learning goes on while the question is open.
            if (step != Step.LEARNING) listening?.cancel()
            leaving = true
        }
    }
    BackHandler { onBack() }
    if (leaving) {
        ConfirmDialog(
            icon = R.drawable.ic_back,
            question = stringResource(if (leadsOut) R.string.train_leave_question else R.string.train_back_question),
            text = stringResource(if (leadsOut) R.string.train_leave_text else R.string.train_back_text),
            confirm = stringResource(if (leadsOut) R.string.train_leave else R.string.train_back),
            dismiss = stringResource(R.string.skip_stay),
            onConfirm = {
                leaving = false
                goBack()
            },
            onDismiss = { leaving = false },
        )
    }

    Box(Modifier.fillMaxSize()) {
        LavaLight(loudness = { smoothLevel.value }, quiet = true)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = Space.large, end = Space.large, top = Space.small, bottom = Space.large),
            verticalArrangement = Arrangement.spacedBy(Space.large),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.back))
                }
                Text(stringResource(R.string.train_title), style = MaterialTheme.typography.titleLarge)
            }
            MeterBar(step.number.toFloat() / Step.RESULT.number)
            Text(
                stringResource(R.string.train_step, step.number, Step.RESULT.number),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = Space.small),
            )
            AnimatedContent(
                targetState = step,
                transitionSpec = { slide(forward = targetState >= initialState) },
                label = "step",
            ) { shown ->
                Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
                    when (shown) {
                        Step.PHRASE -> {
                            Heading(
                                stringResource(R.string.train_phrase_title), stringResource(R.string.train_phrase_desc),
                                Modifier.appear(0),
                            )
                            LabelledField(stringResource(R.string.train_phrase_label), Modifier.appear(1), indent = Space.small) {
                                OutlinedTextField(
                                    value = phrase,
                                    onValueChange = { phrase = it.take(40) },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    ),
                                    modifier = it,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(Space.small),
                                modifier = Modifier
                                    .appear(2)
                                    .horizontalScroll(rememberScrollState()),
                            ) {
                                val suggestions = if (command != null) {
                                    (listOf(proposal) + command.texts.examples).distinct()
                                } else {
                                    listOf("Hey Claude", "Ehi Claude", "Ciao Claude", "Claude")
                                }
                                suggestions.forEach { suggestion ->
                                    SuggestionChip(
                                        onClick = { phrase = suggestion },
                                        label = { Text(suggestion) },
                                        colors = SuggestionChipDefaults.suggestionChipColors(
                                            containerColor = cardColor(),
                                            labelColor = MaterialTheme.colorScheme.onSurface,
                                        ),
                                    )
                                }
                            }
                            BigButton(stringResource(R.string.next), Modifier.appear(3), enabled = phrase.isNotBlank()) { step = Step.SAMPLES }
                        }

                        Step.SAMPLES -> {
                            Heading(
                                stringResource(R.string.train_samples_title, phrase.trim()),
                                stringResource(R.string.train_samples_desc),
                                Modifier.appear(0),
                            )
                            RecorderPanel(activity, { level }, stringResource(R.string.train_say_now, phrase.trim()), Modifier.appear(1))
                            SampleDots(samples.size, Modifier.appear(2))
                            RecordButton(R.string.train_record, activity, Modifier.appear(3), { listening?.cancel() }) { recordSamples() }
                        }

                        Step.ORDINARY -> {
                            Heading(
                                stringResource(R.string.train_ordinary_title),
                                stringResource(R.string.train_ordinary_desc, phrase.trim()),
                                Modifier.appear(0),
                            )
                            Panel(Modifier.appear(1), color = MaterialTheme.colorScheme.secondaryContainer) {
                                ReadAlong(texts[reading]) { readUpTo }
                            }
                            RecorderPanel(activity, { level }, stringResource(R.string.train_read_now), Modifier.appear(2)) { progress }
                            RecordButton(R.string.train_record_ordinary, activity, Modifier.appear(3), { listening?.cancel() }) { recordReading() }
                        }

                        Step.LEARNING -> {
                            Heading(
                                stringResource(R.string.train_learning_title), stringResource(R.string.train_learning),
                                Modifier.appear(0),
                            )
                            val gathering = rememberFollowing(
                                remember { snapshotFlow { learnedPart } }, dampingRatio = 1f, stiffness = GATHERING_STIFFNESS,
                            )
                            VoicePrint(
                                phrase.trim(), smoothLevel,
                                Modifier
                                    .appear(1)
                                    .padding(vertical = Space.large)
                                    .semantics { progressBarRangeInfo = ProgressBarRangeInfo(learnedPart, 0f..1f) },
                            ) { gathering.value }
                            PillButton(
                                stringResource(R.string.action_stop), { listening?.cancel() },
                                Modifier.appear(2).fillMaxWidth(),
                            )
                        }

                        Step.RESULT -> result?.let { trained ->
                            val (title, text) = when (trained.quality) {
                                TrainingQuality.GOOD -> R.string.train_good_title to R.string.train_good_desc
                                TrainingQuality.FAIR -> R.string.train_fair_title to R.string.train_fair_desc
                                TrainingQuality.POOR -> R.string.train_poor_title to R.string.train_poor_desc
                            }
                            if (trained.quality == TrainingQuality.GOOD) Achieved()
                            Heading(stringResource(title), stringResource(text), Modifier.appear(1))
                            val save = {
                                if (command != null) {
                                    VoiceCommands.save(context, command, trained.model, newApp)
                                } else {
                                    AppSettings(context).activePhrase = PersonalStore(context).save(trained.model)
                                }
                                onDone(true)
                            }
                            val saving = stringResource(if (startsListening) R.string.train_save else R.string.train_save_only)
                            val again = stringResource(R.string.train_again)
                            // A phrase that is hard to tell apart is better recorded once more.
                            val poor = trained.quality == TrainingQuality.POOR
                            BigButton(if (poor) again else saving, Modifier.appear(2), onClick = if (poor) ::restart else save)
                            PillButton(if (poor) saving else again, if (poor) save else ::restart, Modifier.appear(3).fillMaxWidth())
                        }
                    }
                }
            }
            Column {
                AnimatedVisibility(problem != null, enter = unfold, exit = fold) {
                    // Keeps its text while fading out.
                    var text by remember { mutableIntStateOf(R.string.train_error_mic) }
                    problem?.let { text = it }
                    // The distance belongs to what unfolds, so that it grows along with it.
                    Box(Modifier.padding(bottom = Space.large)) {
                        Panel(color = MaterialTheme.colorScheme.errorContainer) {
                            Swap(stringResource(text)) {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
                Text(
                    stringResource(R.string.train_privacy),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = Space.small),
                )
            }
        }
    }
}

/** Runs [work] so that it leaves the processor to the animations whenever they need it. */
private inline fun <T> behindThePicture(work: () -> T): T {
    val before = Process.getThreadPriority(Process.myTid())
    Process.setThreadPriority(LOW_PRIORITY)
    try {
        return work()
    } finally {
        Process.setThreadPriority(before)
    }
}

@Composable
private fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    PillButton(text, onClick, modifier.fillMaxWidth(), main = true, enabled = enabled)
}

/** Starts listening, and meanwhile offers to stop. */
@Composable
private fun RecordButton(
    @StringRes text: Int, activity: Activity, modifier: Modifier, onStop: () -> Unit, onStart: () -> Unit,
) {
    Swap(activity == Activity.IDLE, modifier, Alignment.Center) { idle ->
        if (idle) {
            BigButton(stringResource(text), onClick = onStart)
        } else {
            PillButton(stringResource(R.string.action_stop), onStop, Modifier.fillMaxWidth())
        }
    }
}

/** The training went well: a check that springs up, with a ring of light running out from it. */
@Composable
private fun Achieved() {
    val look = LocalLook.current
    val grown = remember { Animatable(0f) }
    val ring = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { ring.animateTo(1f, tween(900, 160, LinearOutSlowInEasing)) }
        grown.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow))
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Space.large)
            .drawBehind {
                val left = 1f - ring.value
                if (ring.value > 0f && left > 0f) {
                    drawCircle(look.glow.copy(alpha = 0.6f * left), (28 + 36 * ring.value).dp.toPx(), style = Stroke(2.dp.toPx()))
                }
            }
            .graphicsLayer {
                scaleX = grown.value
                scaleY = grown.value
            },
    ) { Badge(R.drawable.ic_check, size = 56) }
}

/** One dot per recording; each fills with a small bounce. */
@Composable
private fun SampleDots(done: Int, modifier: Modifier) {
    val brush = accentBrush()
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val description = stringResource(R.string.train_samples_count, done, SAMPLES)
    Row(
        horizontalArrangement = Arrangement.spacedBy(Space.medium, Alignment.CenterHorizontally),
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description },
    ) {
        repeat(SAMPLES) { index ->
            val fill = animateFloatAsState(
                if (index < done) 1f else 0f,
                spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow),
                label = "dot",
            )
            Canvas(Modifier.size(20.dp)) {
                drawCircle(empty)
                drawCircle(brush, radius = size.minDimension / 2 * fill.value.coerceAtLeast(0f))
            }
        }
    }
}

@Composable
private fun RecorderPanel(
    activity: Activity, level: () -> Float, prompt: String, modifier: Modifier, progress: (() -> Float)? = null,
) {
    Panel(modifier) {
        Swap(activity) { shown ->
            Text(
                when (shown) {
                    Activity.IDLE -> stringResource(R.string.train_idle)
                    Activity.LISTENING -> prompt
                    Activity.WORKING -> stringResource(R.string.train_working)
                },
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        Meter(R.string.train_level, level)
        if (progress != null) Meter(R.string.train_time, progress)
    }
}
