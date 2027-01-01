package io.github.serifdrms.heyclaude.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/**
 * Every distance between elements, in steps of four. The same kind of neighbours are equally far
 * apart on every page, so a new element takes one of these instead of a number of its own.
 */
internal object Space {
    /** A title and its description, a picture and the name below it. */
    val tiny = 4.dp

    /** What belongs together: buttons side by side, a heading and what is below it. */
    val small = 8.dp

    /** Side by side in a row: icon, text and control. */
    val medium = 12.dp

    /** One after the other: the parts of a card, and the cards themselves. Also the edge of the page. */
    val large = 16.dp

    /** From the edge of a card to what is in it. */
    val card = 20.dp
}

/** How far the area that reacts to a tap reaches past what can be seen of it, above and below. */
internal val TouchReach = Space.small

/**
 * Lets the element reach past the room it takes up, so that it doesn't push its neighbours away.
 * For touch areas and boxes that are larger than the content that has to line up.
 */
internal fun Modifier.outset(horizontal: Dp = 0.dp, top: Dp = 0.dp, bottom: Dp = 0.dp): Modifier =
    layout { measurable, constraints ->
        val side = horizontal.roundToPx()
        val above = top.roundToPx()
        val below = bottom.roundToPx()
        val placeable = measurable.measure(constraints.offset(side * 2, above + below))
        // Not below zero while the element is still unfolding.
        val height = constraints.constrainHeight((placeable.height - above - below).coerceAtLeast(0))
        layout(placeable.width - side * 2, height) { placeable.place(-side, -above) }
    }
