package io.github.serifdrms.heyclaude.ui

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.service.ListenerState
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import io.github.serifdrms.heyclaude.ui.theme.Look
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val RINGS = 2

/** Reach of the light relative to the width of the orb's square. */
internal const val ORB_HALF = 0.57f

/** Size of the microphone in the middle. */
internal val ORB_SYMBOL = 64.dp

internal enum class OrbState { OFF, PAUSED, LISTENING, HEARD }

/** How far the light reaches, which follows the sensitivity: [share] is 0..1, [pulse] a ring sent out at each step. */
@Stable
internal class Reach {
    var share by mutableFloatStateOf(0.5f)
    val pulse = Animatable(1f)
}

/** Loudness that rises and falls softly instead of jumping with every audio chunk. */
@Composable
internal fun rememberSmoothLoudness(): State<Float> {
    val raw by ListenerState.loudness.collectAsStateWithLifecycle()
    return animateFloatAsState(raw, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow), label = "loudness")
}

/**
 * The home page's only control: a glow without outline, with thin rings around it. Faint when off;
 * breathing and swelling with the voice while listening; a wave of light when the phrase is
 * recognised. Tapping it starts or stops.
 */
@Composable
internal fun Orb(
    state: OrbState,
    loudness: State<Float>,
    actionLabel: String,
    reach: Reach? = null,
    onClick: () -> Unit,
) {
    val look = LocalLook.current
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val dark = scheme.background.luminance() < 0.5f

    val energy = animateFloatAsState(
        when (state) {
            OrbState.OFF -> 0f
            OrbState.PAUSED -> 0.35f
            else -> 1f
        },
        tween(800, easing = FastOutSlowInEasing),
        label = "energy",
    )
    // The voice only moves the orb while it's really listening.
    val voice = animateFloatAsState(if (state == OrbState.LISTENING) 1f else 0f, tween(400), label = "voice")
    // Rests while another page is in view, where it would only cost battery.
    var visible by remember { mutableStateOf(false) }
    val idle = if (visible) rememberInfiniteTransition(label = "orb") else null
    val breath = idle.loop(tween(3_200, easing = FastOutSlowInEasing), RepeatMode.Reverse)
    val drift = idle.loop(tween(14_000, easing = LinearEasing))
    val ripple = idle.loop(tween(7_000, easing = LinearEasing))
    val pushes = rememberRingPushes()
    val wave = remember { Animatable(1f) }
    LaunchedEffect(state) {
        if (state == OrbState.HEARD) {
            wave.snapTo(0f)
            wave.animateTo(1f, tween(1_400, easing = FastOutSlowInEasing))
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .widthIn(max = 380.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .onVisibilityChanged { visible = it }
            .handover { handover, bounds -> handover.orb = bounds }
            // Inside, so that the light behind it stays where it is.
            .enter(Entrance.POP, returning = true),
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pressable(source),
        ) {
            val on = energy.value
            val center = Offset(size.width / 2, size.height / 2)
            val half = size.minDimension * ORB_HALF
            val swell = 1f + (0.07f * breath.value + 0.38f * loudness.value * voice.value) * on
            val wide = 1f + 0.24f * ((reach?.share ?: 0.5f) - 0.5f)
            orbLight(look, dark, center, half * swell * wide, on, drift.value * 2f * PI.toFloat())

            // Thin rings that travel outward. The voice pushes them, each a little after the one before.
            if (on > 0.02f) {
                pushes.forEachIndexed { i, push ->
                    val phase = (ripple.value + i / RINGS.toFloat()) % 1f
                    val sound = push.value.coerceAtLeast(0f) * voice.value
                    // Comes up softly near the light, then thins out to nothing on the way.
                    val fade = (phase / 0.2f).coerceAtMost(1f) * (1f - phase)
                    drawCircle(
                        scheme.onBackground.copy(alpha = (0.2f + 0.25f * sound).coerceAtMost(0.4f) * fade * on),
                        radius = half * (0.34f + 0.48f * phase + 0.2f * sound),
                        center = center,
                        style = Stroke((1f + 0.8f * sound).dp.toPx()),
                    )
                }
            }

            val step = reach?.pulse?.value ?: 1f
            if (step < 1f) {
                drawCircle(
                    look.glow.copy(alpha = 0.55f * (1f - step) * on),
                    radius = half * (0.24f + 0.58f * step),
                    center = center,
                    style = Stroke((0.5f + 2.5f * (1f - step)).dp.toPx()),
                )
            }

            // Recognised: a soft wave of light, brightest at its crest
            val t = wave.value
            if (t < 1f) {
                val crest = 0.12f + 0.5f * t
                val peak = 0.5f * (1f - t)
                drawCircle(
                    Brush.radialGradient(
                        0f to look.glow.copy(alpha = peak * 0.3f),
                        crest * 0.5f to look.glow.copy(alpha = peak * 0.55f),
                        crest to look.glow.copy(alpha = peak),
                        crest + 0.12f to look.glow.copy(alpha = peak * 0.5f),
                        crest + 0.24f to look.glow.copy(alpha = peak * 0.14f),
                        crest + 0.36f to look.glow.copy(alpha = 0f),
                        center = center,
                        radius = half * 1.15f,
                    ),
                    half * 1.15f,
                    center,
                )
            }
        }

        // Only the middle reacts to touch, not the haze around it.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize(0.62f)
                .clip(CircleShape)
                .clickable(source, indication = null, onClickLabel = actionLabel, role = Role.Button) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
        ) {
            AnimatedContent(
                targetState = state,
                transitionSpec = {
                    (fadeIn(tween(300, 80)) + scaleIn(tween(350, 80), initialScale = 0.7f)) togetherWith
                        (fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.8f))
                },
                contentAlignment = Alignment.Center,
                label = "symbol",
            ) { shown ->
                Symbol(
                    icon = when (shown) {
                        OrbState.HEARD -> R.drawable.ic_check
                        OrbState.OFF -> R.drawable.ic_logo_mic_off
                        else -> R.drawable.ic_logo_mic
                    },
                    description = actionLabel,
                    tint = if (shown == OrbState.OFF) scheme.onSurfaceVariant else Color.White,
                    shadow = shown != OrbState.OFF,
                    size = if (shown == OrbState.HEARD) 60.dp else ORB_SYMBOL,
                )
            }
        }
    }
}

/** From 0 to 1 over and over, or still at 0 without a transition. */
@Composable
private fun InfiniteTransition?.loop(pace: TweenSpec<Float>, repeat: RepeatMode = RepeatMode.Restart): State<Float> =
    this?.animateFloat(0f, 1f, infiniteRepeatable(pace, repeat), label = "loop") ?: remember { mutableFloatStateOf(0f) }

/** An icon with an optional soft shadow, which keeps white readable on the light. */
@Composable
private fun Symbol(@DrawableRes icon: Int, description: String, tint: Color, shadow: Boolean, size: Dp) {
    val painter = painterResource(icon)
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(20.dp)) {
        // Older Android versions can't blur, and an unblurred copy would look like a smudge.
        if (shadow && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Icon(
                painter,
                contentDescription = null,
                tint = lerp(LocalLook.current.accentStart, Color.Black, 0.78f).copy(alpha = 0.55f),
                modifier = Modifier
                    .size(size)
                    .offset(y = 2.dp)
                    .blur(9.dp, BlurredEdgeTreatment.Unbounded),
            )
        }
        Icon(painter, contentDescription = description, tint = tint, modifier = Modifier.size(size))
    }
}

/** The same loudness followed ever more lazily, so a word runs through the rings like a wave. */
@Composable
private fun rememberRingPushes(): List<State<Float>> {
    val raw by ListenerState.loudness.collectAsStateWithLifecycle()
    return List(RINGS) { i ->
        animateFloatAsState(raw, spring(dampingRatio = 0.6f, stiffness = 260f / (1f + i * 1.3f)), label = "ring")
    }
}

/**
 * The light of the home page, [half] being about half its visible width. The opening draws the
 * same light, which is how one can turn into the other.
 */
internal fun DrawScope.orbLight(
    look: Look, dark: Boolean, center: Offset, half: Float, on: Float, turn: Float, fade: Float = 1f,
) {
    val strength = (0.16f + 0.84f * on) * fade
    // Light shows less on a bright page, so there it needs more colour.
    val rich = if (dark) 1f else 1.45f
    // A wide warm haze, then patches of light that drift around each other, then a
    // deeper heart. Every edge fades to nothing, so no shape can be made out.
    softLight(if (dark) look.glowDeep else look.accentEnd, 0.5f * rich * strength, center, half * 0.92f)
    val reach = half * 0.17f * (0.4f + 0.6f * on)
    softLight(
        look.accentStart, 0.5f * rich * strength,
        center + Offset(cos(turn), sin(turn)) * reach, half * 0.6f,
    )
    softLight(
        look.glow, 0.42f * rich * strength,
        center + Offset(cos(turn + 2.1f), sin(turn + 2.1f) * 0.8f) * reach, half * 0.54f,
    )
    softLight(
        look.accentEnd, 0.4f * rich * strength,
        center + Offset(cos(-turn + 4.2f) * 0.8f, sin(-turn + 4.2f)) * reach, half * 0.5f,
    )
    // A deeper heart, so the white symbol stands out.
    softLight(look.accentStart, 0.6f * on * fade, center, half * 0.42f)
}

/** Light that falls off like a real glow: quickly near the middle, then ever more gently. */
internal fun DrawScope.softLight(color: Color, alpha: Float, center: Offset, radius: Float) {
    if (alpha <= 0.004f) return
    drawCircle(
        Brush.radialGradient(
            0f to color.copy(alpha = alpha),
            0.15f to color.copy(alpha = alpha * 0.88f),
            0.3f to color.copy(alpha = alpha * 0.62f),
            0.45f to color.copy(alpha = alpha * 0.36f),
            0.6f to color.copy(alpha = alpha * 0.17f),
            0.75f to color.copy(alpha = alpha * 0.06f),
            0.88f to color.copy(alpha = alpha * 0.015f),
            1f to color.copy(alpha = 0f),
            center = center,
            radius = radius,
        ),
        radius,
        center,
    )
}
