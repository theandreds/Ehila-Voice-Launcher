package io.github.serifdrms.heyclaude.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.abs
import kotlin.math.exp

/** How long something takes to unfold, at least. Until then the page keeps following it. */
private const val UNFOLD_MS = 500L
private const val LIMIT_MS = 1_500L

/** How long the page takes to get going, and how closely it follows then. */
private const val START_MS = 180f
private const val FOLLOW_MS = 85f

/** A scrolling page, and how much of it the clock and the navigation take away, in pixels. */
internal class PageView(val scroll: ScrollState, private val top: Float, private val bottom: Float) {
    /** How far to scroll until the middle of [item] is in the middle, or its top at the top if it is too tall. */
    private fun distance(item: LayoutCoordinates): Float {
        val free = scroll.viewportSize - top - bottom
        val spare = (free - item.size.height).coerceAtLeast(0f)
        return item.positionInRoot().y - (top + spare / 2)
    }

    /**
     * Brings [item] to the middle while it is still unfolding and others may be closing, which moves
     * everything. So it looks again in every frame instead of heading for a fixed place. A finger on
     * the page ends it.
     */
    suspend fun centre(item: () -> LayoutCoordinates?) = scroll.scroll {
        val start = withFrameMillis { it }
        var last = start
        while (last - start < LIMIT_MS) {
            val now = withFrameMillis { it }
            val left = item()?.takeIf { it.isAttached }?.let(::distance) ?: break
            val pace = ((now - start) / START_MS).coerceAtMost(1f) * (1f - exp(-(now - last) / FOLLOW_MS))
            val moved = scrollBy(left * pace)
            last = now
            if (now - start > UNFOLD_MS && (abs(left) < 1f || moved == 0f)) break
        }
    }
}

internal val LocalPageView = staticCompositionLocalOf<PageView?> { null }

/** Centres the element on the page when it opens. [opened] says what is open in it, null when nothing is. */
@Composable
internal fun Modifier.centredOnOpening(opened: Any?): Modifier {
    val page = LocalPageView.current ?: return this
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var before by remember { mutableStateOf(opened) }
    LaunchedEffect(opened) {
        // What was open from the start stays where it is.
        val changed = opened != before
        before = opened
        if (changed && opened != null) page.centre { place[0] }
    }
    return onGloballyPositioned { place[0] = it }
}
