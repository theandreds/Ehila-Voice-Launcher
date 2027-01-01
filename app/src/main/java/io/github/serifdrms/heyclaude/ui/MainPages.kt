package io.github.serifdrms.heyclaude.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.LaunchMethod
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.service.ListenerService
import io.github.serifdrms.heyclaude.service.ListenerState
import io.github.serifdrms.heyclaude.service.ListenerStatus
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.settings.OwnApp
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import io.github.serifdrms.heyclaude.wakeword.ModelCatalog
import io.github.serifdrms.heyclaude.wakeword.PersonalStore
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val NEIGHBOUR_DELAY_MS = 700L

/** Below the status bar, where scrolled content fades out. */
private val FADE = 20.dp

/** What the navigation pill takes up at the bottom. */
internal val PILL_ROOM = 104.dp

private val Pages = listOf(
    R.drawable.ic_home to R.string.tab_home,
    R.drawable.ic_mic to R.string.tab_voice,
    R.drawable.ic_tune to R.string.tab_settings,
)

/** Home, voice and settings, side by side, with what they share. */
@Composable
internal fun MainPages(
    touring: Boolean,
    onTour: (Boolean) -> Unit,
    onGuide: () -> Unit,
    onTrain: () -> Unit,
    onTrainCommand: (VoiceCommand, newApp: OwnApp?) -> Unit,
    opening: Option?,
    onOpened: () -> Unit,
    onRestored: (message: Int) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = remember { AppSettings(context) }
    val store = remember { PersonalStore(context) }
    val status by ListenerState.status.collectAsStateWithLifecycle()
    val shizuku by ShizukuBridge.status.collectAsStateWithLifecycle()

    var active by remember { mutableStateOf(settings.activePhrase) }
    var saved by remember { mutableStateOf(store.list()) }
    var threshold by remember(active) { mutableFloatStateOf(settings.threshold) }
    var carMode by remember { mutableStateOf(settings.carMode) }
    val driving by ListenerState.driving.collectAsStateWithLifecycle()
    var method by remember { mutableStateOf(settings.launchMethod) }
    val bundled = ModelCatalog.wakeWords.first()
    val phrase = saved.firstOrNull { it.id == active }?.phrase ?: bundled.phrase

    var setup by remember { mutableStateOf(readSetup(context)) }
    LifecycleResumeEffect(Unit) {
        setup = readSetup(context)
        ShizukuBridge.refresh()
        when (ListenerState.status.value) {
            ListenerStatus.PausedLocked, ListenerStatus.PausedHours, ListenerStatus.PausedIdle ->
                ListenerService.recheck(context)
            else -> Unit
        }
        onPauseOrDispose { }
    }

    fun choose(id: String) {
        if (id == active) return
        active = id
        settings.activePhrase = id
        ListenerService.restart(context)
    }

    val pager = rememberPagerState(initialPage = opening?.page ?: 0) { Pages.size }
    val loudness = rememberSmoothLoudness()
    val finder = remember { OptionFinder() }
    val marks = remember { TourMarks() }
    val commands = remember { CommandStates(context) }
    val margin = with(LocalDensity.current) { 120.dp.toPx() }

    fun chooseMethod(value: LaunchMethod) {
        method = value
        settings.launchMethod = value
    }

    fun find(option: Option, light: Boolean = true) {
        scope.launch {
            if (option.page != pager.currentPage) pager.animateScrollToPage(option.page)
            finder.unfold(option)
            finder.show(option, margin, light)
        }
    }

    LaunchedEffect(Unit) {
        if (opening != null) {
            find(opening, light = false)
            onOpened()
        }
    }

    BackHandler(enabled = pager.currentPage != 0) { scope.launch { pager.animateScrollToPage(0) } }

    // The other pages are built once the first one is on screen, so the app opens sooner.
    var neighbours by remember { mutableIntStateOf(0) }
    val revealed = LocalRevealed.current
    LaunchedEffect(revealed) {
        if (!revealed) return@LaunchedEffect
        repeat(Pages.lastIndex) {
            delay(NEIGHBOUR_DELAY_MS)
            neighbours++
        }
    }

    Box(Modifier.fillMaxSize()) {
        val handover = LocalHandover.current
        // 1 on the home page, 0 on the others, and in between while swiping.
        val homeShare = { (1f - abs(pager.currentPage + pager.currentPageOffsetFraction)).coerceIn(0f, 1f) }
        LavaLight(
            loudness = { loudness.value },
            microphone = Lamp(
                strength = when {
                    status == ListenerStatus.Listening -> 1f
                    status.isActive -> 0.5f
                    else -> 0.14f
                },
                source = { handover.orb?.center },
            ),
            home = homeShare,
            stirred = { pager.currentPage + pager.currentPageOffsetFraction },
            // Only the opening, which leads to the home page, keeps it back.
            shown = { 1f - homeShare() * (1f - handover.progress) },
        )
        CompositionLocalProvider(LocalOptionFinder provides finder, LocalEntrances provides true, LocalTourMarks provides marks) {
            HorizontalPager(state = pager, beyondViewportPageCount = neighbours, modifier = Modifier.fillMaxSize()) { page ->
                Page {
                    when (page) {
                        0 -> HomePage(
                            status, phrase, loudness, setup, shizuku, method,
                            carMode = carMode,
                            onCarMode = {
                                carMode = it
                                settings.carMode = it
                            },
                            threshold = threshold,
                            stops = remember(active) { settings.sensitivityStops },
                            recommended = remember(active) { settings.recommendedThreshold },
                            onThreshold = {
                                threshold = it
                                settings.threshold = it
                            },
                            onText = { chooseMethod(LaunchMethod.ASSIST_INTENT) },
                        ) {
                            setup = readSetup(context)
                        }
                        1 -> VoicePage(
                            phrase = phrase,
                            bundled = bundled.phrase,
                            saved = saved,
                            active = active,
                            canTrain = setup.microphone,
                            loudness = loudness,
                            onChooseBundled = { choose(bundled.id) },
                            onChoose = { choose(it) },
                            onDelete = {
                                if (it == active) choose(bundled.id)
                                store.delete(it)
                                saved = store.list()
                            },
                            onTrain = onTrain,
                            commands = commands,
                            onTrainCommand = onTrainCommand,
                            onSetupChanged = { setup = readSetup(context) },
                        )
                        else -> SettingsPage(
                            settings, method, shizuku, onRestored,
                            onFind = { find(it) },
                            onGuide = onGuide,
                            onTour = { onTour(true) },
                            setup = setup,
                            onSetupChanged = { setup = readSetup(context) },
                        ) { chooseMethod(it) }
                    }
                }
            }
        }
        NavigationPill(
            pager,
            loudness,
            marks,
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = Space.large),
        ) { page ->
            scope.launch {
                pager.animateScrollToPage(
                    page, animationSpec = settle(),
                )
            }
        }
        if (touring) {
            // Decided once, so that the tour doesn't change under way.
            val complete = remember { missingSteps(setup, shizuku, method).isEmpty() }
            Tour(
                marks = marks,
                stops = TourStop.entries.filter { it != TourStop.SETUP || !complete },
                onStop = { stop ->
                    if (pager.currentPage != stop.page) pager.animateScrollToPage(stop.page)
                    if (stop == TourStop.CAR) finder.reveal(Option.CAR, margin)
                },
                onDone = {
                    onTour(false)
                    scope.launch { pager.animateScrollToPage(0) }
                },
            )
        }
    }
}

/** Scrolled content fades out before it reaches the clock and the symbols at the top of the screen. */
@Composable
private fun Modifier.fadeUnderStatusBar(scroll: ScrollState): Modifier {
    val bar = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    return this
        // The separate layer is only paid for while there is something to fade.
        .graphicsLayer {
            compositingStrategy = if (scroll.value > 0) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }
        .drawWithContent {
            drawContent()
            if (scroll.value > 0) {
                val end = bar + FADE.toPx()
                drawRect(
                    Brush.verticalGradient(0f to Color.Transparent, bar / end to Color.Transparent, 1f to Color.Black, endY = end),
                    size = Size(size.width, end),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

/** A scrolling page that leaves room for the status bar and the navigation pill. */
@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density) + with(density) { FADE.toPx() }
    val bottom = WindowInsets.navigationBars.getBottom(density) + with(density) { PILL_ROOM.toPx() }
    val view = remember(scroll, top, bottom) { PageView(scroll, top, bottom) }
    CompositionLocalProvider(LocalPageView provides view) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Space.large),
            modifier = Modifier
                .fillMaxSize()
                .fadeUnderStatusBar(scroll)
                .verticalScroll(scroll)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = Space.large, end = Space.large, top = Space.large, bottom = PILL_ROOM),
            content = content,
        )
    }
}

/**
 * Bottom navigation. The highlight follows the finger while swiping between pages and gives off a
 * little light, onto the bar and past its edge, that grows with the voice.
 */
@Composable
private fun NavigationPill(
    pager: PagerState,
    loudness: State<Float>,
    marks: TourMarks,
    modifier: Modifier,
    onSelect: (Int) -> Unit,
) {
    val look = LocalLook.current
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val cell = 88.dp // Wide enough for the longest name in any language.
    val inset = 6.dp

    fun DrawScope.shine(edge: Float, amount: Float) {
        val x = edge + (pager.currentPage + pager.currentPageOffsetFraction + 0.5f) * cell.toPx()
        val voice = loudness.value
        val center = Offset(x, size.height / 2)
        softLight(look.accentStart, (amount + 0.3f * voice).coerceAtMost(0.95f), center, cell.toPx() * (1.25f + 0.3f * voice))
        softLight(look.accentEnd, (amount * 0.6f + 0.2f * voice).coerceAtMost(0.8f), center, cell.toPx() * 0.85f)
    }

    Row(
        modifier = modifier
            .lifted(CircleShape, 9.dp)
            .drawBehind { shine(inset.toPx(), 0.5f) }
            .clip(CircleShape)
            .background(scheme.surfaceContainerHigh)
            .sheen()
            .border(litEdge(), CircleShape)
            .padding(inset)
            .drawBehind {
                shine(0f, 0.42f)
                val x = (pager.currentPage + pager.currentPageOffsetFraction) * cell.toPx()
                drawRoundRect(
                    Brush.horizontalGradient(listOf(look.accentStart, look.accentEnd), x, x + cell.toPx()),
                    topLeft = Offset(x, 0f),
                    size = Size(cell.toPx(), size.height),
                    cornerRadius = CornerRadius(size.height / 2),
                )
                drawRoundRect(
                    glossBrush(0f, size.height),
                    topLeft = Offset(x, 0f),
                    size = Size(cell.toPx(), size.height),
                    cornerRadius = CornerRadius(size.height / 2),
                )
            },
    ) {
        Pages.forEachIndexed { index, (icon, label) ->
            val selected = pager.targetPage == index
            val tint by animateColorAsState(
                if (selected) look.onAccent else scheme.onSurfaceVariant, tween(Pace.CHANGE), label = "tab",
            )
            val grow = animateFloatAsState(
                if (selected) 1.06f else 1f,
                spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
                label = "tab symbol",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .then(if (index == 1) Modifier.mark(marks, TourStop.VOICE) else Modifier)
                    .size(cell, 54.dp)
                    .clip(CircleShape)
                    .selectable(selected = selected, role = Role.Tab) {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelect(index)
                    },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        painterResource(icon),
                        contentDescription = stringResource(label),
                        tint = tint,
                        modifier = Modifier.graphicsLayer {
                            scaleX = grow.value
                            scaleY = grow.value
                        },
                    )
                    // The name of the open page; the others have room for their symbol only.
                    AnimatedVisibility(selected, enter = unfold, exit = fold) {
                        Text(
                            stringResource(label),
                            color = tint,
                            // The bar can't grow, so the name stays the same size with larger text.
                            style = MaterialTheme.typography.labelSmall.run {
                                with(LocalDensity.current) { copy(fontSize = 11.dp.toSp(), lineHeight = 15.dp.toSp()) }
                            },
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.clearAndSetSemantics { }, // The symbol is called the same.
                        )
                    }
                }
            }
        }
    }
}
