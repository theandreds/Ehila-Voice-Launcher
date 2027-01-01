package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.core.FloatSpringSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

/*
 * What moves all the time, as opposed to the short animations in Motion.kt. A fast display shows 120
 * pictures a second, which nobody can tell from fewer in slow and soft movements, but which costs
 * battery. So these skip pictures, and all of them skip the same ones.
 */

internal enum class Tempo {
    /** About 30 steps a second, for what is slow or has no sharp edges. */
    CALM,

    /** About 60, for what follows a voice. */
    LIVELY,

    /** As many as the display shows, for what follows a finger. */
    FULL,
}

/** Decides in which frames things move. Every calm step is a lively one too. Main thread only. */
internal class Beat {
    private var frame = 0L
    private var lively = 0L
    private var calm = 0L

    fun isDue(now: Long, tempo: Tempo): Boolean {
        if (now != frame) {
            frame = now
            // A clock that went back is a new one.
            if (now - lively !in 0 until LIVELY_NANOS) {
                lively = now
                if (now - calm !in 0 until CALM_NANOS) calm = now
            }
        }
        return when (tempo) {
            Tempo.CALM -> calm == now
            Tempo.LIVELY -> lively == now
            Tempo.FULL -> true
        }
    }

    private companion object {
        // A little less than two and four pictures at 120 Hz, since they never come quite evenly.
        const val LIVELY_NANOS = 13_300_000L
        const val CALM_NANOS = 27_000_000L
    }
}

private val beat = Beat()

/** After a longer break nothing jumps ahead. */
private const val LONGEST_STEP = 0.1f

/**
 * Calls [step] with the seconds since the last time, for as long as it isn't cancelled. Frames only
 * come while the app is on screen, so this costs nothing in the background.
 */
internal suspend fun keepMoving(tempo: () -> Tempo, step: (seconds: Float) -> Unit) {
    var last = 0L
    while (true) {
        withFrameNanos { now ->
            if (last == 0L) {
                last = now
            } else if (beat.isDue(now, tempo())) {
                val passed = (now - last) / 1e9f
                last = now
                step(passed.coerceAtMost(LONGEST_STEP))
            }
        }
    }
}

/** Runs after a changing value like something on a spring, in the steps of the [Beat]. */
private class Follower(private val spring: FloatSpringSpec) {
    val place = mutableFloatStateOf(0f)
    private var speed = 0f
    private var last = 0L

    suspend fun follow(target: Float) {
        while (place.floatValue != target) {
            withFrameNanos { now ->
                val from = place.floatValue
                // Hardly any way to go, such as the noise of a quiet room.
                val tempo = if (abs(target - from) < SMALL) Tempo.CALM else Tempo.LIVELY
                if (!beat.isDue(now, tempo)) return@withFrameNanos
                // The first step after a rest has no earlier one to measure from.
                if (now - last !in 1..LONGEST_NANOS) last = now - FIRST_NANOS
                // The spring only counts whole milliseconds; the rest is left for the next step.
                val passed = (now - last) / MILLI * MILLI
                last += passed
                val next = spring.getValueFromNanos(passed, from, target, speed)
                speed = spring.getVelocityFromNanos(passed, from, target, speed)
                if (abs(target - next) < ARRIVED && abs(speed) < ARRIVED * 10) {
                    speed = 0f
                    place.floatValue = target
                } else {
                    place.floatValue = next
                }
            }
        }
    }

    private companion object {
        const val SMALL = 0.04f
        const val ARRIVED = 0.002f
        const val MILLI = 1_000_000L
        const val FIRST_NANOS = 16_666_667L
        const val LONGEST_NANOS = 100_000_000L
    }
}

/**
 * The latest value of [source], softened by a spring. Reading it while drawing redraws only that;
 * the page isn't rebuilt with every sound.
 */
@Composable
internal fun rememberFollowing(source: Flow<Float>, dampingRatio: Float, stiffness: Float): State<Float> {
    val follower = remember(dampingRatio, stiffness) { Follower(FloatSpringSpec(dampingRatio, stiffness)) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(source, follower, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) { source.collectLatest(follower::follow) }
    }
    return follower.place
}
