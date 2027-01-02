package io.github.serifdrms.heyclaude.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** Bars on either side of the one in the middle. */
private const val SIDE = 20

/** How long a sound takes from one bar to the next on its way out. */
private const val STEP_SECONDS = 0.022f

/** Where the meter's scale goes from a quiet room to somebody speaking, and how far up a voice is. */
private const val QUIET = 0.25f
private const val SPEECH = 0.5f

/** How faint the music is, and over how much of the way to the sides it turns into the voice. */
private const val MUSIC_ALPHA = 0.32f
private const val KNOWN_EDGE = 0.6f

/** The height of a bar as music: slow swells that wander across, each bar a little different. */
private fun music(bar: Int, time: Float): Float {
    val swells = 0.5f + 0.3f * sin(bar * 0.55f - time * 1.3f) + 0.2f * sin(bar * 0.21f + time * 0.8f)
    return 0.05f + 0.2f * swells * (0.55f + 0.45f * sin(bar * 2.3f + time * 1.1f))
}

private fun smooth(value: Float): Float = value.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** What moves the bars: time, and the voice running from the middle outward. */
private class Wave {
    var time by mutableFloatStateOf(0f)
        private set
    private val heard = FloatArray(SIDE + 1)

    /** How strongly the voice lifts the bar this far from the middle, 0 to 1. Read it together with [time]. */
    fun voice(distance: Int) = heard[distance]

    fun advance(seconds: Float, loudness: Float) {
        val passed = 1 - exp(-seconds / STEP_SECONDS)
        for (i in SIDE downTo 1) heard[i] += (heard[i - 1] - heard[i]) * passed
        heard[0] = ((loudness - QUIET) / SPEECH).coerceIn(0f, 1f)
        time += seconds
    }
}

/**
 * The voice as a print of bars, each [phrase] having its own, in white that
 * runs out into the colours of the theme. It always breathes a little, and what
 * the microphone hears runs through it from the middle to the sides. It rests while it is out of
 * sight and when the phone's animations are turned off.
 *
 * While the app learns the voice, [learned] goes from 0 to 1: at first the same bars are faint music
 * in the background, and the print gathers out of it from the middle.
 */
@Composable
internal fun VoicePrint(
    phrase: String, loudness: State<Float>, modifier: Modifier = Modifier, learned: () -> Float = { 1f },
) {
    val look = LocalLook.current
    val (start, end) = lineAccent()
    // White like the button below it; on a light page, where white would vanish, the same dark tone as there.
    val core = look.action
    val own = remember(phrase) { (phrase.lowercase().hashCode() and 0xff) / 255f }
    val wave = remember { Wave() }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val motion = coroutineContext[MotionDurationScale]
        snapshotFlow { visible && motion?.scaleFactor != 0f }.collectLatest { moving ->
            if (moving) keepMoving({ Tempo.LIVELY }) { wave.advance(it, loudness.value) }
        }
    }
    Canvas(modifier.onVisibilityChanged { visible = it }.fillMaxWidth().height(112.dp)) {
        val time = wave.time
        val part = learned()
        softLight(look.accentStart, (0.4f + 0.4f * wave.voice(0)) * (0.3f + 0.7f * part), center, size.width * (0.42f + 0.06f * wave.voice(0)))
        for (i in 0..2 * SIDE) {
            val at = i / (2f * SIDE)
            val x = size.width * (0.06f + 0.88f * at)
            val distance = abs(i - SIDE)
            val swell = exp(-((at - 0.5f) * 3.1f).let { it * it })
            // Plain in the middle, taking on the theme's colours towards the sides.
            val tint = ((distance / SIDE.toFloat() - 0.3f) / 0.6f).coerceIn(0f, 1f)
            val shape = abs(sin(i * (1.7f + 0.4f * own)) * 0.55f + sin(i * 0.73f + own * 6f) * 0.45f)
            val breath = sin(time * 2.1f - distance * 0.42f)
            val flicker = 0.5f + 0.5f * sin(time * 11f + i * 2.4f)
            val voice = wave.voice(distance) * (0.3f + 0.7f * swell)
            val print = 0.055f + 0.4f * swell * shape * (0.78f + 0.24f * breath) + voice * (0.1f + 0.2f * flicker)
            // The voice comes out of the music in the middle first.
            val known = smooth((part * (1 + KNOWN_EDGE) - distance / SIDE.toFloat()) / KNOWN_EDGE)
            val height = lerp(music(i, time), print, known)
            val half = size.height * height.coerceAtMost(0.48f)
            drawLine(
                lerp(core, if (i < SIDE) start else end, tint)
                    .copy(alpha = lerp(MUSIC_ALPHA, (0.55f + 0.45f * swell + 0.3f * voice).coerceAtMost(1f), known)),
                Offset(x, center.y - half),
                Offset(x, center.y + half),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}
