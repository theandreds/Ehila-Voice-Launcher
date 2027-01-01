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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import io.github.serifdrms.heyclaude.ui.theme.Look
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest

/**
 * The home page's background. The only light comes from [source], the microphone, and reaches out
 * over the page from there. [share] is how much of the home page is in view.
 */
@Composable
internal fun MicrophoneLight(strength: Float, loudness: () -> Float, share: () -> Float, source: () -> Offset?) {
    val look = LocalLook.current
    val power = animateFloatAsState(strength, tween(900, easing = FastOutSlowInEasing), label = "power")
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Canvas(Modifier.fillMaxSize()) {
        drawRect(look.background)
        val from = source() ?: return@Canvas
        val light = share() * power.value
        // On a light page only strong colour reads as light; pale tones vanish.
        val haze = if (dark) look.glowDeep else look.accentEnd
        softLight(haze, (if (dark) 0.5f else 0.62f) * light, from, size.width * (1.25f + 0.3f * loudness()))
        softLight(look.accentStart, (if (dark) 0.16f else 0.26f) * light, from, size.width * (0.85f + 0.3f * loudness()))
    }
}

/**
 * Wide zones of dark and bright colour that slowly flow into each other, with a fine film grain,
 * like the wax in a lava lamp seen from very near. They move by themselves; a voice makes them a
 * little faster and brighter. With [quiet] no zone gets very bright, for pages with text all over
 * the background instead of on cards.
 */
@Composable
internal fun LavaLight(loudness: () -> Float, quiet: Boolean = false, share: () -> Float = { 1f }) {
    val look = LocalLook.current
    val wax = remember(look) { Wax(look) }
    val loud by rememberUpdatedState(loudness)
    val visible by rememberUpdatedState(share)
    val lamp = remember { createLamp() }

    // Time runs faster with the voice. Adding it up frame by frame avoids any jump in position.
    var time by remember { mutableFloatStateOf(160f) }
    LaunchedEffect(Unit) {
        // Stands still, and costs nothing, while it can't be seen.
        snapshotFlow { visible() > 0f }.collectLatest { seen ->
            var last = 0L
            while (seen) {
                withFrameNanos { now ->
                    val passed = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.1f)
                    last = now
                    time += passed * (0.45f + 0.9f * loud())
                }
            }
        }
    }

    Canvas(Modifier.fillMaxSize()) {
        val amount = share()
        if (amount <= 0f) return@Canvas
        if (lamp == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            simpleLava(wax, time, amount, quiet)
        } else {
            drawLava(lamp as RuntimeShader, wax, time, amount, loudness(), quiet)
        }
    }
}

/** The colours of the lava, all taken from the theme, whatever its two accent colours are. */
private class Wax(look: Look) {
    private val dark = look.background.luminance() < 0.5f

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
private fun Color.within(least: Float, most: Float): Color {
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
private fun DrawScope.drawLava(lamp: RuntimeShader, wax: Wax, time: Float, share: Float, voice: Float, quiet: Boolean) {
    lamp.setFloatUniform("size", size.width, size.height)
    lamp.setFloatUniform("time", time)
    lamp.setFloatUniform("share", share)
    lamp.setFloatUniform("voice", voice)
    lamp.setFloatUniform("calm", wax.calm)
    lamp.setFloatUniform("full", if (quiet) wax.calm else 1f)
    lamp.setColorUniform("ground", wax.ground.toArgb())
    lamp.setColorUniform("first", wax.first.toArgb())
    lamp.setColorUniform("second", wax.second.toArgb())
    lamp.setColorUniform("pale", wax.pale.toArgb())
    drawRect(ShaderBrush(lamp))
}

/** Much the same with a few wide soft lights, without the grain, for Android versions before 13. */
private fun DrawScope.simpleLava(wax: Wax, time: Float, share: Float, quiet: Boolean) {
    drawRect(wax.ground, alpha = share)
    fun light(color: Color, strength: Float, x: Float, y: Float, radius: Float) =
        softLight(color, strength * share, Offset(size.width * x, size.height * y), size.width * radius)

    val bright = if (quiet) wax.calm else 1f
    light(wax.first, 0.6f, 0.1f + 0.2f * sin(time * 0.11f), 0.34f + 0.2f * sin(time * 0.09f + 1f), 1.1f)
    light(wax.first, 0.9f, 0.8f + 0.2f * sin(time * 0.10f + 2f), 0.7f + 0.25f * sin(time * 0.08f), 1.2f)
    light(wax.second, 0.95f * bright, 1f + 0.12f * sin(time * 0.12f + 1f), 0.2f + 0.16f * sin(time * 0.1f), 0.8f)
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
layout(color) uniform half4 ground;
layout(color) uniform half4 first;
layout(color) uniform half4 second;
layout(color) uniform half4 pale;

half4 main(float2 p) {
    float2 at = p / size.x;
    // Bending the page twice turns plain waves into zones that flow around each other.
    float2 q = at;
    q += 0.26 * sin(q.yx * float2(1.7, 1.5) + float2(0.13, -0.10) * time + float2(0.4, 1.3));
    q += 0.13 * sin(q.yx * float2(2.9, 2.3) + float2(-0.11, 0.15) * time + float2(2.0, 0.6));
    float broad = sin(1.5 * q.x + 2.5 * q.y + 0.16 * time);
    float cross = sin(2.2 * q.x - 1.7 * q.y - 0.12 * time + 1.1);
    float lit = smoothstep(-0.8, 0.95, 0.85 * broad + 0.3 * cross + 0.35 * voice);
    float warm = smoothstep(-0.35, 1.15, 0.5 * broad + 0.65 * cross + 0.3 * voice);
    float white = smoothstep(0.3, 1.6, 0.75 * broad - 0.75 * cross + 0.25 * voice);
    // Text starts at the left edge, and titles reach furthest, so the brightest light keeps to the right.
    float clear = at.x + 0.25 * (q.x - at.x) - 0.2 * (1.0 - smoothstep(0.2, 0.7, at.y));
    float room = mix(calm, full, smoothstep(0.3, 1.0, clear));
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
