package io.github.serifdrms.heyclaude.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.mayRecord
import io.github.serifdrms.heyclaude.service.ListenerService
import io.github.serifdrms.heyclaude.service.ListenerState
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.settings.Chat
import io.github.serifdrms.heyclaude.settings.OwnApp
import io.github.serifdrms.heyclaude.ui.theme.LocalLook

/** The whole app: the opening on top of the screens, which are built and wait underneath it. */
@Composable
fun EhilaScreens(intro: Boolean) {
    var showIntro by rememberSaveable { mutableStateOf(intro) }
    var revealed by rememberSaveable { mutableStateOf(!intro) }
    val handover = remember { Handover(shown = !showIntro) }

    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalRevealed provides revealed, LocalHandover provides handover) { Screens() }
        if (showIntro) {
            Intro(
                handover = handover,
                onReveal = { revealed = true },
                onDone = {
                    revealed = true
                    showIntro = false
                },
            )
        }
    }
}

private val OwnAppSaver = listSaver<OwnApp?, String>(
    save = { app -> app?.let { listOfNotNull(it.packageName, it.name, it.chat?.name, it.chat?.number, it.chat?.language, it.chat?.translation) }.orEmpty() },
    restore = { if (it.isEmpty()) null else OwnApp(it[0], it[1], chat = if (it.size >= 4) Chat(it[2], it[3], it.getOrNull(4), it.getOrNull(5)) else null) },
)

/** In the order they follow each other, which decides the direction they slide in from. */
private enum class Place { GUIDE, PAGES, TRAINING }

@Composable
private fun Screens() {
    val context = LocalContext.current
    var place by rememberSaveable { mutableStateOf(if (AppSettings(context).guideSeen) Place.PAGES else Place.GUIDE) }
    var guideStep by rememberSaveable { mutableStateOf(GuideStep.WELCOME) }
    var trainingFrom by rememberSaveable { mutableStateOf(Place.PAGES) }
    var touring by rememberSaveable { mutableStateOf(false) }
    var trainingCommand by rememberSaveable { mutableStateOf<VoiceCommand?>(null) }
    // The app of a command that is still to be made.
    var newApp by rememberSaveable(stateSaver = OwnAppSaver) { mutableStateOf<OwnApp?>(null) }
    // Where the pages should open, to come back to the option that was left for training.
    var returnTo by rememberSaveable { mutableStateOf<Option?>(null) }
    var generation by rememberSaveable { mutableIntStateOf(0) }
    var resumeAfterTraining by rememberSaveable { mutableStateOf(false) }

    fun train(command: VoiceCommand? = null, app: OwnApp? = null) {
        trainingCommand = command
        newApp = app
        returnTo = if (place == Place.PAGES) command?.texts?.option ?: Option.TRAINING else null
        // Training needs the microphone for itself.
        resumeAfterTraining = ListenerState.status.value.isActive
        ListenerService.stop(context)
        trainingFrom = place
        place = Place.TRAINING
    }

    fun leaveGuide(completed: Boolean) {
        AppSettings(context).guideSeen = true
        if (completed && context.mayRecord) ListenerService.start(context)
        touring = completed
        place = Place.PAGES
    }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        AnimatedContent(
            targetState = place to generation,
            transitionSpec = {
                if (targetState.first == initialState.first) fade() else slide(forward = targetState.first > initialState.first)
            },
            // A new generation throws away everything the pages remember, so they read it afresh.
            contentKey = { (place, generation) -> generation * Place.entries.size + place.ordinal },
            label = "screen",
            modifier = Modifier
                .fillMaxSize()
                .background(LocalLook.current.background),
        ) { (shown) ->
            when (shown) {
                Place.GUIDE -> Guide(
                    step = guideStep,
                    onStep = { guideStep = it },
                    onTrain = { train() },
                    onSkip = { leaveGuide(completed = false) },
                    onDone = { leaveGuide(completed = true) },
                )
                Place.TRAINING -> TrainScreen(
                    command = trainingCommand,
                    newApp = newApp,
                    startsListening = trainingFrom == Place.PAGES && trainingCommand == null,
                    onDone = { saved ->
                        val guided = trainingFrom == Place.GUIDE
                        if (saved && guided) guideStep = GuideStep.LOOK
                        place = trainingFrom
                        // The guide starts listening itself, once it is through.
                        if (resumeAfterTraining || (saved && !guided && trainingCommand == null)) ListenerService.start(context)
                    },
                )
                Place.PAGES -> MainPages(
                    touring = touring,
                    onTour = { touring = it },
                    onGuide = {
                        guideStep = GuideStep.WELCOME
                        touring = false
                        place = Place.GUIDE
                    },
                    onTrain = { train() },
                    onTrainCommand = ::train,
                    opening = returnTo,
                    onOpened = { returnTo = null },
                    onRestored = { message ->
                        ListenerService.restart(context)
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        generation++
                    },
                )
            }
        }
    }
}
