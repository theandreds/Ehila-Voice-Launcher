package io.github.serifdrms.heyclaude.ui

import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import io.github.serifdrms.heyclaude.ui.theme.Look
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest

/** How fast the lava flows, and how much faster a loud voice makes it. */
private const val FLOW = 1f
private const val FLOW_VOICE = 1.2f

/**
 * Swiping between pages stirs the lava: each page passed gives it a push that fades within about a
 * second. At full push it flows this much faster, is carried along this far a second, and is
 * twisted by this angle.
 */
private const val STIR_FLOW = 17f
private const val STIR_DRIFT = 5f
private const val STIR_TWIST = 1.7f
private const val STIR_FADE_SECONDS = 0.75f

/** The microphone on the home page as a source of light: where it is and how strongly it shines. */
internal class Lamp(val strength: Float, val source: () -> Offset?)

/**
 * The background of every page: wide zones of dark and bright colour that flow into each other,
 * with a fine film grain, like the wax in a lava lamp seen from very near. They move by themselves;
 * a voice makes them faster and brighter.
 *
 * On the home page, of which [home] is in view, the zones get their light from the [microphone]:
 * they gather and glow around it while the app listens, and are dim when it doesn't. With [quiet]
 * no zone gets very bright, for pages with text all over the background instead of on cards.
 * [stirred] is the place of the finger or pages in the direction of swiping, in pages: as it
 * changes, the lava is stirred that way, and then calms down. [shown] fades it all in.
 */
@Composable
internal fun LavaLight(
    loudness: () -> Float,
    quiet: Boolean = false,
    microphone: Lamp? = null,
    home: () -> Float = { 0f },
    stirred: () -> Float = { 0f },
    shown: () -> Float = { 1f },
) {
    val look = LocalLook.current
    val wax = remember(look) { Wax(look) }
    val loud by rememberUpdatedState(loudness)
    val visible by rememberUpdatedState(shown)
    val place by rememberUpdatedState(stirred)
    val shader = remember { createLamp() }
    val power = animateFloatAsState(microphone?.strength ?: 0f, tween(900, easing = FastOutSlowInEasing), label = "power")

    // Time runs faster with the voice. Adding it up step by step avoids any jump in position.
    // The voice is taken over in the same steps: read while drawing, it would redraw the whole
    // background for every picture the display can show.
    var voice by remember { mutableFloatStateOf(0f) }
    var time by remember { mutableFloatStateOf(160f) }
    var push by remember { mutableFloatStateOf(0f) }
    var drift by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        snapshotFlow { visible() > 0f }.collectLatest { seen ->
            if (!seen) return@collectLatest
            var before = place()
            val tempo = {
                when {
                    abs(push) > 0.25f || place() != before -> Tempo.FULL
                    push != 0f -> Tempo.LIVELY
                    else -> Tempo.CALM
                }
            }
            keepMoving(tempo) { step ->
                val here = place()
                push = ((push + here - before) * exp(-step / STIR_FADE_SECONDS)).coerceIn(-1.5f, 1.5f)
                if (abs(push) < 0.01f) push = 0f
                before = here
                drift += step * STIR_DRIFT * push
                voice = loud()
                time += step * (FLOW + FLOW_VOICE * voice + STIR_FLOW * abs(push))
            }
        }
    }

    // Kept as a picture of its own. Otherwise Android would work out the background again whenever
    // anything in front of it moves.
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        drawRect(look.background)
        val amount = shown()
        if (amount <= 0f) return@Canvas
        val from = microphone?.source?.invoke()
        val near = if (from == null) 0f else home()
        if (shader == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            simpleLava(wax, time, amount, quiet, near, power.value)
        } else {
            drawLava(shader as RuntimeShader, wax, time, amount, voice, quiet, near, from ?: Offset.Zero, power.value, drift, push * STIR_TWIST)
        }
        if (from != null && near > 0f) {
            val light = amount * near * power.value
            // On a light page only strong colour reads as light; pale tones vanish.
            val haze = if (wax.dark) look.glowDeep else look.accentEnd
            softLight(haze, (if (wax.dark) 0.34f else 0.5f) * light, from, size.width * (0.95f + 0.3f * voice))
            softLight(look.accentStart, (if (wax.dark) 0.14f else 0.22f) * light, from, size.width * (0.7f + 0.3f * voice))
        }
    }
}

/** The colours of the lava, all taken from the theme, whatever its two accent colours are. */
private class Wax(look: Look) {
    val dark = look.background.luminance() < 0.5f

    /** Between the lights: never plain black or grey, but a shade of the theme's own colour. */
    val ground = lerp(look.background, look.accentStart, if (dark) 0.13f else 0.1f)
    val first = if (dark) {
        lerp(look.accentStart, Color.Black, 0.12f).within(0f, 0.22f)
    } else {
        lerp(look.accentStart, Color.White, 0.28f).within(0.38f, 1f)
    }
    val second = if (dark) look.accentEnd.within(0f, 0.62f) else lerp(look.accentEnd, Color.White, 0.12f).within(0.45f, 1f)
    val pale = lerp(look.accentEnd, Color.White, if (dark) 0.72f else 0.85f)

    /** How much of the bright light is let in behind text. Dark text bears more than white text. */
    val calm = if (dark) 0.2f else 0.7f
}

/** Darkens or lightens a colour until its luminance lies within the limits, so text stays readable on it. */
internal fun Color.within(least: Float, most: Float): Color {
    var color = this
    repeat(40) {
        color = when {
            color.luminance() > most -> lerp(color, Color.Black, 0.06f)
            color.luminance() < least -> lerp(color, Color.White, 0.06f)
            else -> return color
        }
    }
    return color
}

/** Any, so that older Android versions never have to know the class. */
private fun createLamp(): Any? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return try {
        RuntimeShader(LAVA)
    } catch (e: IllegalArgumentException) {
        Log.w("Ambient", "This phone can't run the shader", e)
        null
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun DrawScope.drawLava(
    lamp: RuntimeShader, wax: Wax, time: Float, share: Float, voice: Float, quiet: Boolean,
    home: Float, source: Offset, power: Float, drift: Float, twist: Float,
) {
    lamp.setFloatUniform("size", size.width, size.height)
    lamp.setFloatUniform("time", time)
    lamp.setFloatUniform("share", share)
    lamp.setFloatUniform("voice", voice)
    lamp.setFloatUniform("calm", wax.calm)
    lamp.setFloatUniform("full", if (quiet) wax.calm else 1f)
    lamp.setFloatUniform("home", home)
    lamp.setFloatUniform("source", source.x, source.y)
    lamp.setFloatUniform("power", power)
    lamp.setFloatUniform("drift", drift)
    lamp.setFloatUniform("twist", twist)
    lamp.setColorUniform("ground", wax.ground.toArgb())
    lamp.setColorUniform("first", wax.first.toArgb())
    lamp.setColorUniform("second", wax.second.toArgb())
    lamp.setColorUniform("pale", wax.pale.toArgb())
    drawRect(ShaderBrush(lamp))
}

/** Much the same with a few wide soft lights, without the grain, for Android versions before 13. */
private fun DrawScope.simpleLava(wax: Wax, time: Float, share: Float, quiet: Boolean, home: Float, power: Float) {
    drawRect(wax.ground, alpha = share)
    val lit = share * (1f + (0.45f + 0.55f * power - 1f) * home)
    fun light(color: Color, strength: Float, x: Float, y: Float, radius: Float) =
        softLight(color, strength * lit, Offset(size.width * x, size.height * y), size.width * radius)

    // On the home page the text is in the middle, so the bright light keeps to the bottom.
    val bright = if (quiet) wax.calm else 1f
    val above = bright + (wax.calm - bright) * home
    light(wax.first, 0.6f, 0.1f + 0.2f * sin(time * 0.11f), 0.34f + 0.2f * sin(time * 0.09f + 1f), 1.1f)
    light(wax.first, 0.9f, 0.8f + 0.2f * sin(time * 0.10f + 2f), 0.7f + 0.25f * sin(time * 0.08f), 1.2f)
    light(wax.second, 0.95f * above, 1f + 0.12f * sin(time * 0.12f + 1f), 0.2f + 0.16f * sin(time * 0.1f), 0.8f)
    light(wax.second, 0.8f * bright, 0.85f + 0.15f * sin(time * 0.09f), 0.9f + 0.12f * sin(time * 0.11f + 3f), 0.8f)
    light(wax.pale, 0.8f * bright * bright, 0.95f + 0.1f * sin(time * 0.1f + 4f), 1f + 0.1f * sin(time * 0.13f), 0.5f)
}

private const val LAVA = """
uniform float2 size;
uniform float time;
uniform float share;
uniform float voice;
uniform float calm;
uniform float full;
uniform float home;
uniform float2 source;
uniform float power;
uniform float drift;
uniform float twist;
layout(color) uniform half4 ground;
layout(color) uniform half4 first;
layout(color) uniform half4 second;
layout(color) uniform half4 pale;

half4 main(float2 p) {
    float2 at = p / size.x;
    // Bending the page twice turns plain waves into zones that flow around each other.
    // Stirring twists the middle of the page and carries the zones along, each layer differently.
    float2 arm = at - float2(0.5, 0.5 * size.y / size.x);
    float angle = twist * exp(-1.6 * dot(arm, arm));
    float2 q = at - arm + float2(
        arm.x * cos(angle) - arm.y * sin(angle),
        arm.x * sin(angle) + arm.y * cos(angle));
    q += 0.26 * sin(q.yx * float2(1.7, 1.5) + float2(0.13, -0.10) * time + float2(0.4 + 0.5 * drift, 1.3));
    q += 0.13 * sin(q.yx * float2(2.9, 2.3) + float2(-0.11, 0.15) * time + float2(2.0, 0.6 - 0.6 * drift));
    float broad = sin(1.5 * q.x + 2.5 * q.y + 0.16 * time + drift);
    float cross = sin(2.2 * q.x - 1.7 * q.y - 0.12 * time + 1.1 + 1.4 * drift);
    // On the home page the microphone draws the zones together and lights them.
    float2 away = at - source / size.x;
    float halo = home * power * exp(-3.5 * dot(away, away));
    float lit = smoothstep(-0.8, 0.95, 0.85 * broad + 0.3 * cross + 0.35 * voice + 0.7 * halo);
    lit *= mix(1.0, 0.45 + 0.55 * power, home);
    float warm = smoothstep(-0.35, 1.15, 0.5 * broad + 0.65 * cross + 0.3 * voice);
    float white = smoothstep(0.3, 1.6, 0.75 * broad - 0.75 * cross + 0.25 * voice);
    // Text starts at the left edge, and titles reach furthest, so the brightest light keeps to the right.
    float clear = at.x + 0.25 * (q.x - at.x) - 0.2 * (1.0 - smoothstep(0.2, 0.7, at.y));
    float room = mix(calm, full, smoothstep(0.3, 1.0, clear));
    // The home page has its text in the middle. Further down there is room for more light, though
    // never more than the microphone gives.
    room = mix(room, mix(calm, full, smoothstep(1.75, 2.3, at.y) * (0.2 + 0.4 * power)), home);
    // Nearly white only low on the page, away from the title.
    white *= smoothstep(0.5, 1.5, at.y);
    float3 color = mix(float3(ground.rgb), float3(first.rgb), lit * sqrt(room));
    color = mix(color, float3(second.rgb), lit * warm * room);
    color = mix(color, float3(pale.rgb), white * room * room);
    // Film grain; it also keeps the dark gradients from showing bands.
    float3 h = fract(p.xyx * 0.1031);
    h += dot(h, h.yzx + 33.33);
    color += (fract((h.x + h.y) * h.z) - 0.5) * 0.12;
    return half4(half3(clamp(color, 0.0, 1.0)) * half(share), half(share));
}
"""
