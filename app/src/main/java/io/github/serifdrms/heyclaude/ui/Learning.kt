package io.github.serifdrms.heyclaude.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

private const val BARS = 23
private const val NOTES = 3
private const val BEATS_PER_SECOND = 1.7f

/** With the phone's animations off: a moment at which the picture looks good standing still. */
private const val STILL = 2.5f

/**
 * A voice in music: the bars of an equaliser dance and notes rise from them, and a wave runs through
 * the middle. As [learned] goes from 0 to 1 the music steps back and the voice stands out.
 */
@Composable
internal fun VoiceInMusic(learned: () -> Float, modifier: Modifier = Modifier) {
    var time by remember { mutableFloatStateOf(STILL) }
    LaunchedEffect(Unit) { if (!withoutMotion()) keepMoving({ Tempo.LIVELY }) { time += it } }
    val note = painterResource(R.drawable.ic_music)
    val ink = MaterialTheme.colorScheme.onSurface
    val (start, end) = lineAccent()
    val path = remember { Path() }
    Canvas(modifier.fillMaxWidth().height(132.dp)) {
        val clear = learned().coerceIn(0f, 1f)
        music(ink, 0.3f - 0.18f * clear, time)
        notes(note, ink, 0.6f - 0.3f * clear, time)
        voice(path, Brush.horizontalGradient(listOf(start, end)), 0.3f + 0.7f * clear, time)
    }
}

private fun DrawScope.music(color: Color, alpha: Float, time: Float) {
    val step = size.width / BARS
    val width = step * 0.56f
    // Jumps up with every beat and sinks back until the next one.
    val kick = exp(-3.5f * (time * BEATS_PER_SECOND % 1f))
    repeat(BARS) { i ->
        val own = abs(sin(time * (1.9f + 0.37f * (i * 7 % 5)) + i * 1.3f))
        val beat = if (i % 4 < 2) kick else 0.35f * kick
        val height = size.height * (0.12f + 0.38f * own + 0.3f * beat)
        drawRoundRect(
            color,
            topLeft = Offset(i * step + (step - width) / 2, size.height - height),
            size = Size(width, height),
            cornerRadius = CornerRadius(width / 2),
            alpha = alpha,
        )
    }
}

private fun DrawScope.notes(note: Painter, color: Color, alpha: Float, time: Float) {
    val tint = ColorFilter.tint(color)
    // All the same size: the symbol would be worked out again for each other one, in every frame.
    val side = 22.dp.toPx()
    repeat(NOTES) { i ->
        val way = (time * 0.28f + i / NOTES.toFloat()) % 1f
        val x = size.width * (0.2f + 0.3f * i) + 8.dp.toPx() * sin(time * 1.6f + i * 2f)
        translate(x - side / 2, (size.height - side) * (0.75f - 0.75f * way)) {
            with(note) { draw(Size(side, side), alpha * sin(PI.toFloat() * way), tint) }
        }
    }
}

private fun DrawScope.voice(path: Path, brush: Brush, strength: Float, time: Float) {
    path.rewind()
    val step = 2.dp.toPx()
    val middle = size.height * 0.5f
    var x = 0f
    while (x <= size.width) {
        val at = x / size.width
        // Swells and fades like syllables, and is still at both edges.
        val syllables = 0.55f + 0.45f * sin(at * 13f - time * 3.1f)
        val swing = sin(at * 62f - time * 9f) * syllables * sin(PI.toFloat() * at)
        val y = middle + size.height * 0.3f * strength * swing
        if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
        x += step
    }
    drawPath(
        path, brush, alpha = 0.5f + 0.5f * strength,
        style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}
