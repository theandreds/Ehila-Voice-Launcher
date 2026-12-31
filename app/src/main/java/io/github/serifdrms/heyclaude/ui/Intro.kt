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
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.service.ListenerState
import io.github.serifdrms.heyclaude.service.ListenerStatus
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import io.github.serifdrms.heyclaude.ui.theme.Look
import kotlin.math.PI
import kotlin.math.sin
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

/** The app's name as the title of the home page, or [scale] times as large but otherwise identical. */
@Composable
internal fun appNameStyle(scale: Float = 1f): TextStyle {
    val title = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal)
    if (scale == 1f) return title
    // By way of pixels, because Android enlarges big text less than small text.
    return with(LocalDensity.current) {
        title.copy(
            fontSize = (title.fontSize.toPx() * scale).toSp(),
            lineHeight = (title.lineHeight.toPx() * scale).toSp(),
            letterSpacing = (title.letterSpacing.toPx() * scale).toSp(),
        )
    }
}

private const val NAME_SCALE = 1.9f
private const val ARRIVED = 0.8f
private const val ENTER_MS = 900
private const val PAUSE_MS = 80L
private const val MORPH_MS = 800

private val Swift = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val Bounce = CubicBezierEasing(0.3f, 1.7f, 0.5f, 1f)
private val Glide = CubicBezierEasing(0.55f, 0f, 0.1f, 1f)

/**
 * The opening: a point of light appears, the two sound waves of the logo unroll around it and the
 * name rises. Then it becomes the home page: the light settles into the page's glow, the waves
 * close and thin out into its rings, and the name moves up into the title. A tap skips ahead.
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

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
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
            val listening = ListenerState.status.value == ListenerStatus.Listening
            val on = if (listening || handover.bright) 1f else 1f - move
            val grown = Swift.transform(part(t, 0f, 0.6f))
            if (grown > 0f && own > 0f) {
                orbLight(look, dark, at, half * (0.25f + 0.75f * grown), on, turn = m * 0.5f, fade = grown * own)
            }

            logo(
                look, scheme.onBackground, at,
                unit = size.minDimension * 0.46f,
                half = half,
                dot = Bounce.transform(part(t, 0.02f, 0.34f)),
                inner = Swift.transform(part(t, 0.16f, 0.66f)),
                outer = Swift.transform(part(t, 0.28f, 0.82f)),
                open = move,
                alpha = own,
            )
        }

        Text(
            stringResource(R.string.app_name),
            style = appNameStyle(NAME_SCALE),
            color = scheme.onBackground,
            modifier = Modifier
                .offset(y = 150.dp)
                .onGloballyPositioned { name = it.boundsInRoot() }
                .graphicsLayer {
                    val rise = Swift.transform(part(enter.value, 0.54f, 0.9f))
                    val move = Glide.transform(part(morph.value, 0.02f, ARRIVED))
                    val target = handover.title
                    val start = name
                    transformOrigin = TransformOrigin(0f, 0f)
                    // Steps back a little while it passes the light, so the two don't compete.
                    val passing = 1f - 0.4f * sin(move * PI.toFloat())
                    alpha = if (handover.named) 0f else rise.coerceIn(0f, 1f) * passing
                    if (target != null && start != null) {
                        val scale = 1f + (target.height / start.height - 1f) * move
                        scaleX = scale
                        scaleY = scale
                        translationX = (target.left - start.left) * move
                        translationY = (target.top - start.top) * move + (1f - rise) * 24.dp.toPx()
                    } else {
                        translationY = (1f - rise) * 24.dp.toPx()
                    }
                },
        )
    }
}

/** How far [t] has come between [from] and [to], from 0 to 1. */
private fun part(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

private fun mix(from: Float, to: Float, amount: Float) = from + (to - from) * amount

/**
 * The logo, [unit] wide, the same shape as the app icon. [dot], [inner] and [outer] go from 0
 * (absent) to 1 (complete). As [open] goes to 1, the waves close into the thin rings that surround
 * a light reaching [half], and the point melts into it.
 */
private fun DrawScope.logo(
    look: Look, line: Color, center: Offset, unit: Float, half: Float,
    dot: Float, inner: Float, outer: Float, open: Float, alpha: Float,
) {
    val brush = Brush.linearGradient(
        listOf(look.accentEnd, look.accentStart),
        center - Offset(unit / 2, unit / 2),
        center + Offset(unit / 2, unit / 2),
    )
    val width = mix(unit * 0.091f, 1.dp.toPx(), Swift.transform(open))

    fun wave(radius: Float, ring: Float, start: Float, sweep: Float, progress: Float, strength: Float) {
        if (progress <= 0f || alpha <= 0f) return
        val r = mix(radius, ring, open)
        val shape = Stroke(width, cap = StrokeCap.Round)
        val from = start - 120f * (1f - progress) - 100f * open // turns into place, then on as it closes
        val length = mix(sweep * progress, 360f, open)
        val corner = center - Offset(r, r)
        val box = Size(r * 2, r * 2)
        val visible = alpha * progress.coerceAtMost(1f)
        drawArc(brush, from, length, false, corner, box, alpha = visible * strength * (1f - open), style = shape)
        drawArc(SolidColor(line), from, length, false, corner, box, alpha = visible * 0.16f * open, style = shape)
    }
    wave(unit * 0.455f, half * 0.72f, -20f, 250f, outer, 0.85f)
    wave(unit * 0.264f, half * 0.46f, 30f, 260f, inner, 1f)
    if (dot > 0f) {
        val melt = part(open, 0f, 0.35f)
        drawCircle(
            lerp(look.accentEnd, Color.White, 0.55f),
            unit * 0.109f * dot * (1f + 0.5f * melt),
            center,
            alpha = alpha * (1f - melt),
        )
    }
}
