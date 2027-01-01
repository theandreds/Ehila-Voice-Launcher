package io.github.serifdrms.heyclaude.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** What the tour points at, in order, and the page each is on. */
internal enum class TourStop(val page: Int, @StringRes val title: Int, @StringRes val text: Int) {
    MICROPHONE(0, R.string.setup_mic, R.string.tour_mic),
    CAR(0, R.string.car_title, R.string.tour_car),
    SETUP(0, R.string.setup_title, R.string.tour_setup),
    VOICE(1, R.string.tab_voice, R.string.tour_voice),
    SEARCH(2, R.string.tab_settings, R.string.tour_settings),
}

/** Where the elements of the tour are on the screen right now. */
internal class TourMarks {
    val places = mutableStateMapOf<TourStop, Rect>()
}

internal val LocalTourMarks = staticCompositionLocalOf { TourMarks() }

internal fun Modifier.mark(marks: TourMarks, stop: TourStop): Modifier =
    onGloballyPositioned { marks.places[stop] = it.boundsInRoot() }

/**
 * A quick look around: everything dims except the element being explained. A tap anywhere goes on.
 * [onStop] brings the element into view.
 */
@Composable
internal fun Tour(marks: TourMarks, stops: List<TourStop>, onStop: suspend (TourStop) -> Unit, onDone: () -> Unit) {
    val look = LocalLook.current
    var stop by rememberSaveable { mutableStateOf(TourStop.MICROPHONE) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var ending by remember { mutableStateOf(false) }
    val shown = remember { Animatable(0f) }
    val top = WindowInsets.statusBars
    val bottom = WindowInsets.navigationBars

    LaunchedEffect(Unit) {
        delay(450) // The page is still sliding in.
        shown.animateTo(1f, tween(Pace.SCREEN))
    }
    LaunchedEffect(ending) {
        if (!ending) return@LaunchedEffect
        shown.animateTo(0f, tween(Pace.CHANGE))
        onDone()
    }
    LaunchedEffect(stop) { onStop(stop) }

    fun next() {
        if (ending || shown.value < 0.5f) return
        val following = stops.getOrNull(stops.indexOf(stop) + 1)
        if (following == null) ending = true else stop = following
    }
    BackHandler {
        val before = stops.getOrNull(stops.indexOf(stop) - 1)
        if (before == null) leaving = true else stop = before
    }
    if (leaving) {
        SkipDialog(
            R.string.skip_tour,
            onSkip = {
                leaving = false
                ending = true
            },
            onStay = { leaving = false },
        )
    }

    // While its page is still on the way, an element has no visible area; the light then waits.
    var target by remember { mutableStateOf(Rect.Zero) }
    val round = stop == TourStop.MICROPHONE
    // Only the middle of the light is the button.
    val place = marks.places[stop]?.let { if (round) Rect(it.center, it.width * 0.29f) else it }
    if (place != null && place.width > 1f && place.height > 1f && place != target) target = place
    val hole = animateRectAsState(target, spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow), label = "hole")
    val corner = animateFloatAsState(if (round) 200f else 34f, tween(400), label = "corner")

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = shown.value }
            .clickable(remember { MutableInteractionSource() }, indication = null) { next() },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            drawRect(Color.Black.copy(alpha = 0.68f))
            val area = hole.value.inflate(8.dp.toPx())
            val radius = CornerRadius(minOf(area.height / 2, corner.value.dp.toPx()))
            drawRoundRect(Color.Black, area.topLeft, area.size, radius, blendMode = BlendMode.Clear)
            drawRoundRect(look.accentEnd, area.topLeft, area.size, radius, style = Stroke(2.dp.toPx()))
        }
        Panel(
            Modifier
                .layout { measurable, constraints ->
                    val card = measurable.measure(constraints.copy(minHeight = 0))
                    val gap = 24.dp.toPx()
                    val first = top.getTop(this) + Space.large.toPx()
                    val last = constraints.maxHeight - bottom.getBottom(this) - Space.large.toPx() - card.height
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        // Below the element if that is in the upper half, otherwise above it.
                        val area = hole.value
                        val y = if (area.center.y < constraints.maxHeight / 2f) area.bottom + gap else area.top - gap - card.height
                        card.place(0, y.coerceIn(first, maxOf(first, last)).roundToInt())
                    }
                }
                .padding(horizontal = Space.large),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            AnimatedContent(
                stop,
                transitionSpec = { fade() },
                label = "tour",
            ) { Label(stringResource(it.title), stringResource(it.text)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Swap("${stops.indexOf(stop) + 1}/${stops.size}") {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.weight(1f))
                val last = stop == stops.last()
                if (!last) TextButton(onClick = { leaving = true }) { Text(stringResource(R.string.guide_skip)) }
                PillButton(stringResource(if (last) R.string.tour_done else R.string.next), { next() })
            }
        }
    }
}
