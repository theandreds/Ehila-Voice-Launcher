package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private const val MARKS = 90
private const val LONG_EVERY = 5
private val ButtonSize = 76.dp

/**
 * The microphone in the new style: a round button whose needle points at a half dial. The scale
 * turns slowly while listening, and its marks rise around the needle with the voice. When the
 * phrase is recognised, they rise one after the other from the needle outwards.
 */
@Composable
internal fun Dial(state: OrbState, loudness: State<Float>, actionLabel: String, onClick: () -> Unit) {
    val look = LocalLook.current
    val relief = look.relief ?: return
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }

    val energy = animateFloatAsState(
        when (state) {
            OrbState.OFF -> 0f
            OrbState.PAUSED -> 0.4f
            else -> 1f
        },
        tween(800, easing = FastOutSlowInEasing),
        label = "energy",
    )
    val voice = animateFloatAsState(if (state == OrbState.LISTENING) 1f else 0f, tween(400), label = "voice")
    val turn = rememberInfiniteTransition(label = "dial").animateFloat(
        0f, 1f, infiniteRepeatable(tween(400_000, easing = LinearEasing), RepeatMode.Restart), label = "turn",
    )
    val wave = remember { Animatable(1f) }
    LaunchedEffect(state) {
        if (state == OrbState.HEARD) {
            wave.snapTo(0f)
            wave.animateTo(1f, tween(1_400, easing = LinearEasing))
        }
    }
    val fill by animateColorAsState(if (state == OrbState.OFF) look.background else look.action, tween(400), label = "button")
    val symbol by animateColorAsState(
        if (state == OrbState.OFF) scheme.onSurfaceVariant else look.onAction, tween(400), label = "symbol",
    )

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .aspectRatio(1.2f)
            .clickable(source, indication = null, onClickLabel = actionLabel, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
    ) {
        Spacer(
            Modifier
                .fillMaxSize()
                .appear(1)
                .drawWithCache {
                    val radius = size.width * 0.41f
                    val center = Offset(size.width / 2, size.height)
                    val top = center.y - radius
                    val circle = Rect(center, radius)
                    val dome = Path().apply { addOval(circle) }
                    val shadows = raisedShadows(relief, 7.dp.toPx())
                    val ink = scheme.onBackground
                    val deep = lerp(look.accentStart, ink, 0.25f)
                    // Starts as a sharp edge at the needle and fades on the way down to the right.
                    val shade = Brush.sweepGradient(
                        0f to deep.copy(alpha = 0.6f),
                        0.08f to deep.copy(alpha = 0.34f),
                        0.18f to deep.copy(alpha = 0.12f),
                        0.25f to deep.copy(alpha = 0f),
                        1f to deep.copy(alpha = 0f),
                        center = center,
                    )
                    val bloom = Offset(center.x + radius * 0.5f, center.y - radius * 0.25f)
                    val ground = Brush.verticalGradient(
                        listOf(look.background.copy(alpha = 0f), look.background), top + radius * 0.5f, center.y,
                    )
                    onDrawBehind {
                        val on = energy.value
                        clipRect(left = -size.width, right = size.width * 2, bottom = center.y) {
                            shadows(dome)
                            rotate(-90f, center) { drawCircle(shade, radius, center, alpha = 0.25f + 0.75f * on) }
                            clipRect(center.x, top, center.x + radius, center.y) {
                                softLight(look.accentEnd, 0.4f * on, bloom, radius * 0.62f)
                            }
                            // The dial has no lower edge: it goes over into the page.
                            drawRect(
                                ground,
                                Offset(-size.width, top + radius * 0.5f),
                                Size(size.width * 3, radius * 0.5f),
                            )
                        }

                        val scale = radius + 10.dp.toPx()
                        val spread = wave.value * 1.3f
                        for (i in 0 until MARKS) {
                            val at = (i * 360f / MARKS + turn.value * 360f) % 360f
                            if (at < 180f) continue // the lower half
                            val off = abs(at - 270f) / 90f // 0 at the needle, 1 at both ends
                            val near = exp(-(off * 2.6f) * (off * 2.6f))
                            val crest = ((off - spread) * 6f).let { exp(-it * it) } * (1f - wave.value)
                            val long = i % LONG_EVERY == 0
                            val push = loudness.value * voice.value * near * (if (long) 1f else 0.7f) + crest
                            val length = (if (long) 12.dp else 6.dp).toPx() + 20.dp.toPx() * push.coerceIn(0f, 1f)
                            val angle = at * PI.toFloat() / 180f
                            val direction = Offset(cos(angle), sin(angle))
                            val strength = (if (long) 0.85f else 0.5f) * (0.45f + 0.55f * on) * ((1f - off) * 5f).coerceAtMost(1f)
                            drawLine(
                                ink.copy(alpha = strength),
                                center + direction * scale,
                                center + direction * (scale + length),
                                strokeWidth = (if (long) 1.4f else 1f).dp.toPx(),
                            )
                        }

                        drawLine(
                            ink.copy(alpha = 0.35f + 0.5f * on),
                            Offset(center.x, ButtonSize.toPx()),
                            Offset(center.x, top),
                            strokeWidth = 1.2.dp.toPx(),
                        )
                    }
                },
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(ButtonSize)
                .handover { handover, bounds -> handover.orb = bounds }
                .pressable(source)
                .raised(CircleShape)
                .background(fill, CircleShape),
        ) {
            Icon(
                painterResource(
                    when (state) {
                        OrbState.HEARD -> R.drawable.ic_check
                        OrbState.OFF -> R.drawable.ic_mic_off
                        else -> R.drawable.ic_mic
                    },
                ),
                contentDescription = actionLabel,
                tint = symbol,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}
