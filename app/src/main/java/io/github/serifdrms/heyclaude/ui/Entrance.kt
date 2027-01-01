package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Whether elements make an entrance when they scroll into view. Only the main pages do that. */
internal val LocalEntrances = staticCompositionLocalOf { false }

/** What an element remembers about the scrolling. */
private class Scroll {
    var last = 0f
    var time = 0L

    /** New on the page, or the page itself is new: it may take its time. */
    var arriving = true

    /** Hasn't been out of view yet, for what is there from the start. Read while drawing. */
    var unmoved by mutableStateOf(true)

    /** Passing by too quickly for an entrance. Read while drawing, so it shows without delay. */
    var hurried by mutableStateOf(false)
}

/** How an element comes in: cards rise, rows inside them slide in, small things pop up, lines are drawn downwards. */
internal enum class Entrance { RISE, SLIDE, POP, DRAW }

private const val STAGGER_MS = 260f
private const val FAST_DP_PER_SECOND = 1_000

/**
 * Brings the element in as it scrolls into view from below, or one after the other from the top
 * when its page is swiped in. Once it is out of sight again, the next time starts afresh.
 * [order] delays neighbours that arrive together. What the opening turns into is there from the
 * start, so it only makes an entrance when [returning] to its page.
 */
@Composable
internal fun Modifier.enter(kind: Entrance, order: Int = 0, returning: Boolean = false): Modifier {
    if (!LocalEntrances.current) return this
    val density = LocalDensity.current
    // Starts just before the element comes into view, rows a little earlier than their card.
    val early = with(density) { (if (kind == Entrance.RISE) 24.dp else 64.dp).toPx() }
    val fast = with(density) { FAST_DP_PER_SECOND.dp.toPx() }
    val away = with(density) { 90.dp.toPx() }
    val shown = remember { Animatable(0f) }
    var inside by remember { mutableStateOf(false) }
    val wait = remember { longArrayOf(0L) }
    val scroll = remember { Scroll() }

    val scope = rememberCoroutineScope()
    val revealed = LocalRevealed.current
    LaunchedEffect(inside, revealed) {
        if (inside) {
            if (!revealed) return@LaunchedEffect
            if (scroll.hurried || (returning && scroll.unmoved)) {
                // Scrolling quickly means looking for something: nothing may be missing then.
                shown.snapTo(1f)
                return@LaunchedEffect
            }
            if (!withoutMotion()) delay(wait[0] + order * 30L)
            val damping = when (kind) {
                Entrance.POP -> 0.65f
                Entrance.DRAW -> 1f
                else -> 0.82f
            }
            shown.animateTo(1f, spring(damping, stiffness = 420f))
        } else {
            shown.snapTo(0f)
        }
    }
    return this
        .onGloballyPositioned { place ->
            val screen = place.findRootCoordinates().size
            val at = place.positionInRoot()
            val now = System.nanoTime()
            // How fast it moves up. After a pause the time says nothing, so the speed counts as low.
            val seconds = ((now - scroll.time) / 1e9f).coerceAtLeast(0.004f)
            val speed = (scroll.last - at.y) / seconds
            scroll.last = at.y
            scroll.time = now
            // Overtaken by the scrolling while still coming in: finish at once.
            if (inside && speed > fast && !scroll.hurried && shown.value < 1f) {
                scroll.hurried = true
                scope.launch { shown.snapTo(1f) }
            }
            val beside = at.x >= screen.width - 1f || at.x + place.size.width <= 1f
            if (beside) {
                wait[0] = -1L
                scroll.unmoved = false
                scroll.arriving = true
                inside = false
            } else if (!inside && at.y < screen.height + early) {
                // Arrived with its page rather than by scrolling: from top to bottom, in turn.
                wait[0] = if (wait[0] < 0L) (STAGGER_MS * (at.y / screen.height).coerceIn(0f, 1f)).toLong() else 0L
                // It also counts as fast if a single frame carried the element well into view.
                scroll.hurried = wait[0] == 0L && !scroll.arriving && (speed > fast || at.y < screen.height * 0.8f)
                scroll.arriving = false
                inside = true
            } else if (inside && at.y > screen.height + away) {
                wait[0] = 0L
                inside = false
            } else if (!inside) {
                // Its page is in view and it is further down: from now on it comes by scrolling.
                wait[0] = 0L
                scroll.arriving = false
            }
        }
        .graphicsLayer {
            // The default would cut off the shadow around the element while it fades in.
            compositingStrategy = CompositingStrategy.ModulateAlpha
            val value = if ((inside && scroll.hurried) || (returning && scroll.unmoved)) 1f else shown.value
            val left = 1f - value
            alpha = if (kind == Entrance.DRAW) (value * 8f).coerceIn(0f, 1f) else value.coerceIn(0f, 1f)
            when (kind) {
                Entrance.RISE -> {
                    translationY = left * 34.dp.toPx()
                    scaleX = 1f - 0.05f * left
                    scaleY = 1f - 0.05f * left
                }
                Entrance.SLIDE -> translationX = left * 22.dp.toPx()
                Entrance.POP -> {
                    scaleX = 1f - 0.4f * left
                    scaleY = 1f - 0.4f * left
                }
                Entrance.DRAW -> Unit
            }
        }
        .then(
            if (kind != Entrance.DRAW) {
                Modifier
            } else {
                Modifier.drawWithContent {
                    val value = if (inside && scroll.hurried) 1f else shown.value
                    if (value >= 1f) {
                        drawContent()
                    } else {
                        // Only the lower end is cut off, not the shadows at the sides.
                        clipRect(-size.width, -size.height, size.width * 2, size.height * value) {
                            this@drawWithContent.drawContent()
                        }
                    }
                }
            },
        )
}
