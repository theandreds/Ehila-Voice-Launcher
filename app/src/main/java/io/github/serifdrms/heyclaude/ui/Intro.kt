package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import io.github.serifdrms.heyclaude.service.ListenerState
import io.github.serifdrms.heyclaude.service.ListenerStatus
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** False while the opening still covers the page, so entrances wait until they can be seen. */
internal val LocalRevealed = compositionLocalOf { true }

/**
 * Where the opening's light and name have to go, and how far the real ones have taken over. The
 * pieces travel to these places, and there the page's own light and title quietly replace them.
 */
internal class Handover(shown: Boolean) {
    var orb by mutableStateOf<Rect?>(null)
    var title by mutableStateOf<Rect?>(null)
    var progress by mutableFloatStateOf(if (shown) 1f else 0f)

    /** The name has arrived. It looks exactly like the title then, so the two simply swap. */
    var named by mutableStateOf(shown)

    /** The light it turns into is lit, whether or not the app is listening yet. */
    var bright by mutableStateOf(false)
}

internal val LocalHandover = staticCompositionLocalOf { Handover(shown = true) }

/** Marks a page element that a piece of the opening turns into. */
@Composable
internal fun Modifier.handover(
    shown: (Handover) -> Float = { it.progress },
    place: (Handover, Rect) -> Unit,
): Modifier {
    val handover = LocalHandover.current
    return this
        .onGloballyPositioned { place(handover, Rect(it.positionInRoot(), it.size.toSize())) }
        .graphicsLayer { alpha = shown(handover) }
}

private const val NAME_SCALE = 1.9f
private const val ARRIVED = 0.8f
private const val ENTER_MS = 900
private const val PAUSE_MS = 80L
private const val MORPH_MS = 800

/** Size of the microphone as a share of the screen's width. */
private const val MIC_SHARE = 0.5f

/** Widths of the strokes that make up the microphone's shadow, in the units of its path. */
private val SHADOW = listOf(4.5f, 5.5f, 6.5f, 7.5f, 8.5f, 9.5f)

private val Swift = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val Pen = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private val Glide = CubicBezierEasing(0.55f, 0f, 0.1f, 1f)

/**
 * The opening: a light comes up, the e of the name is written into it and becomes a microphone, and
 * the name rises. Then it becomes the home page: the light settles into the page's glow, the
 * microphone shrinks into the symbol of the button and sends out the rings around it, and the name
 * moves up into the title. A tap skips ahead.
 */
@Composable
internal fun Intro(handover: Handover, onReveal: () -> Unit, onDone: () -> Unit) {
    val look = LocalLook.current
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val scope = rememberCoroutineScope()
    val enter = remember { Animatable(0f) }
    val morph = remember { Animatable(0f) }
    val reveal by rememberUpdatedState(onReveal)
    val done by rememberUpdatedState(onDone)
    var name by remember { mutableStateOf<Rect?>(null) }
    val mic = remember { MicStrokes() }

    suspend fun becomeHome() {
        scope.launch {
            delay(MORPH_MS * 35L / 100)
            reveal()
        }
        morph.animateTo(1f, tween(MORPH_MS, easing = LinearEasing)) {
            handover.progress = part(value, 0.72f, 0.94f)
            if (value >= ARRIVED) handover.named = true
        }
        handover.progress = 1f
        handover.named = true
        done()
    }

    LaunchedEffect(Unit) {
        // The first frames build the whole app; starting after them keeps the motion smooth.
        repeat(3) { withFrameNanos { } }
        enter.animateTo(1f, tween(ENTER_MS, easing = LinearEasing))
        delay(PAUSE_MS)
        becomeHome()
    }

    var screen by remember { mutableStateOf(Size.Zero) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { screen = it.size.toSize() }
            .clickable(remember { MutableInteractionSource() }, indication = null) {
                if (enter.value < 0.95f && enter.isRunning) {
                    // Jumping ahead cancels the run above, so the rest is started from here.
                    scope.launch {
                        enter.snapTo(1f)
                        becomeHome()
                    }
                }
            }
            .clearAndSetSemantics { },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val t = enter.value
            val m = morph.value
            val move = Glide.transform(part(m, 0f, 0.8f))
            val own = 1f - part(m, 0.74f, 1f) // what is left of the opening's own pieces

            drawRect(
                look.background,
                alpha = 1f - Swift.transform(part(m, 0.12f, 0.8f)),
            )

            val target = handover.orb
            val from = center
            val at = if (target != null) from + (target.center - from) * move else from
            val halfFrom = size.minDimension * 0.42f
            val halfTo = (target?.width ?: size.minDimension) * ORB_HALF
            val half = halfFrom + (halfTo - halfFrom) * move

            // Off, the page's light is only a hint, so the opening's dims on the way there.
            val status = ListenerState.status.value
            val on = if (status == ListenerStatus.Listening || handover.bright) 1f else 1f - move
            val white = if (status.isActive || handover.bright) 1f else 1f - move
            val grown = Swift.transform(part(t, 0f, 0.6f))
            if (grown > 0f && own > 0f) {
                // White needs a warmer ground on a light page, all the way out to the microphone's edge.
                if (!dark) softLight(lerp(look.accentStart, look.accentEnd, 0.35f), grown * (1f - move), at, halfFrom * 1.5f)
                orbLight(look, dark, at, half * (0.25f + 0.75f * grown), on, turn = m * 0.5f, fade = grown * own)
            }
            rings(scheme.onBackground, at, half, move, own)
            mic.draw(
                this, at,
                size = mix(size.minDimension * MIC_SHARE, ORB_SYMBOL.toPx(), move),
                written = t,
                // White as in the button, whose own symbol takes over once it is fully there.
                color = lerp(scheme.onSurfaceVariant, Color.White, white),
                shadow = lerp(look.accentStart, Color.Black, 0.78f).copy(alpha = white),
                alpha = 1f - part(m, 0.94f, 1f),
            )
        }

        Wordmark(
            scale = NAME_SCALE,
            modifier = Modifier
                .offset(y = 150.dp)
                .onGloballyPositioned { name = it.boundsInRoot() }
                .graphicsLayer {
                    val rise = Swift.transform(part(enter.value, 0.54f, 0.9f))
                    val move = Glide.transform(part(morph.value, 0.02f, ARRIVED))
                    val target = handover.title
                    val start = name
                    transformOrigin = TransformOrigin(0f, 0f)
                    var passing = 1f
                    if (target != null && start != null) {
                        val scale = 1f + (target.height / start.height - 1f) * move
                        scaleX = scale
                        scaleY = scale
                        translationX = (target.left - start.left) * move
                        translationY = (target.top - start.top) * move + (1f - rise) * 24.dp.toPx()
                        handover.orb?.let { orb ->
                            // Out of sight while it crosses the microphone, so the two never overlap.
                            val way = Glide.transform(part(morph.value, 0f, 0.8f))
                            val middle = mix(start.top, target.top, move) + start.height * scale / 2
                            val micAt = mix(screen.height / 2, orb.center.y, way)
                            val micHalf = mix(screen.minDimension * MIC_SHARE, ORB_SYMBOL.toPx(), way) / 2
                            val gap = abs(middle - micAt) - micHalf - start.height * scale / 2
                            passing = (gap / 16.dp.toPx()).coerceIn(0f, 1f)
                        }
                    } else {
                        translationY = (1f - rise) * 24.dp.toPx()
                    }
                    alpha = if (handover.named) 0f else rise.coerceIn(0f, 1f) * passing
                },
        )
    }
}

/** How far [t] has come between [from] and [to], from 0 to 1. */
private fun part(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

private fun mix(from: Float, to: Float, amount: Float) = from + (to - from) * amount

/** Two thin rings that spread from the microphone as [move] goes to 1, to where the page's own rings are. */
private fun DrawScope.rings(color: Color, center: Offset, half: Float, move: Float, alpha: Float) {
    if (move <= 0f || alpha <= 0f) return
    for (reach in listOf(0.46f, 0.72f)) {
        drawCircle(color, half * mix(0.2f, reach, move), center, 0.16f * move * alpha, Stroke(1.dp.toPx()))
    }
}

/** The symbol of the button, the same shape as ic_logo_mic, drawn stroke by stroke. */
private class MicStrokes {
    private val letter = PathMeasure().apply { setPath(stroke("M15.6,19.2 L32.4,13.1 A9,9 0 1 0 30.6,22.2"), false) }
    private val holder = PathMeasure().apply { setPath(stroke("M8,20.5 A16.2,16.2 0 0 0 40,20.5"), false) }
    private val shown = Path()

    private fun pen(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

    private fun stroke(data: String) = PathParser().parsePathString(data).toPath()

    /**
     * [written] goes from 0 to 1 while the e is written, its holder opens from the middle and the
     * stand comes down. The soft [shadow] keeps white readable on the light.
     */
    fun draw(
        scope: DrawScope, center: Offset, size: Float, written: Float,
        color: Color, shadow: Color, alpha: Float,
    ) {
        if (written <= 0.02f || alpha <= 0f) return
        shown.rewind()
        letter.getSegment(0f, letter.length * Pen.transform(part(written, 0.02f, 0.5f)), shown)
        val open = Swift.transform(part(written, 0.34f, 0.74f)) / 2
        if (open > 0f) holder.getSegment(holder.length * (0.5f - open), holder.length * (0.5f + open), shown)
        val stand = Swift.transform(part(written, 0.5f, 0.82f))
        if (stand > 0f) {
            shown.moveTo(24f, 36.7f)
            shown.lineTo(24f, 36.7f + 7.3f * stand)
        }
        scope.withTransform({
            translate(center.x - size / 2, center.y - size / 2)
            scale(size / 48f, size / 48f, Offset.Zero)
        }) {
            // Ever wider and fainter strokes instead of a blur, which older Android versions don't have.
            translate(top = 0.8f) {
                for (width in SHADOW) drawPath(shown, shadow, 0.045f * alpha, pen(width))
            }
            drawPath(shown, color, alpha, pen(4f))
        }
    }
}
