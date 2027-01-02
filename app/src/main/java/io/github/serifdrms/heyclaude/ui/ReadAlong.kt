package io.github.serifdrms.heyclaude.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp

/** Slow enough that a corrected guess flows along instead of jumping. */
private const val FLOW_STIFFNESS = 45f

/**
 * The text to read. The accent colour flows through it with a soft edge, as far as [spot], a place
 * between its letters. Only drawn anew while it moves, never laid out again.
 */
@Composable
internal fun ReadAlong(text: String, spot: () -> Float) {
    val accent = MaterialTheme.colorScheme.primary
    val plain = LocalContentColor.current
    val latest by rememberUpdatedState(spot)
    val flowing = rememberFollowing(remember { snapshotFlow { latest() } }, dampingRatio = 1f, stiffness = FLOW_STIFFNESS)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        onTextLayout = { layout = it },
        modifier = Modifier.drawWithContent {
            val drawn = layout
            if (drawn == null || flowing.value <= 0f) drawContent() else flood(drawn, flowing.value, accent, plain, SOFT_EDGE.toPx())
        },
    )
}

private val SOFT_EDGE = 28.dp

/**
 * Draws the text in [color] up to [spot] and [plain] from there on.
 * Counts the lines as one long one, so that the soft edge runs on from
 * the end of a line into the next.
 */
private fun DrawScope.flood(layout: TextLayoutResult, spot: Float, color: Color, plain: Color, soft: Float) {
    val last = layout.layoutInput.text.length
    if (last == 0) return
    val at = spot.coerceAtMost(last.toFloat())
    val line = layout.getLineForOffset(at.toInt().coerceAtMost(last - 1))
    val from = at.toInt().coerceIn(layout.getLineStart(line), last - 1)
    val left = layout.getBoundingBox(from).left
    val right = layout.getBoundingBox(from).right
    var total = 0f
    var place = 0f
    for (i in 0 until layout.lineCount) {
        if (i == line) place = total + left - layout.getLineLeft(i) + (right - left) * (at - from)
        total += layout.getLineRight(i) - layout.getLineLeft(i)
    }
    // Starts with the whole edge before the text and ends with it behind.
    val edge = place / total * (total + soft)
    var before = 0f
    for (i in 0 until layout.lineCount) {
        val x = edge - before + layout.getLineLeft(i)
        clipRect(top = layout.getLineTop(i), bottom = layout.getLineBottom(i)) {
            drawText(layout, Brush.horizontalGradient(listOf(color, plain), startX = x - soft, endX = x))
        }
        before += layout.getLineRight(i) - layout.getLineLeft(i)
    }
}
