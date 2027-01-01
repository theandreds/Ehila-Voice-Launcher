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
        if (look.relief != null) return@Canvas
        val from = source() ?: return@Canvas
        val light = share() * power.value
        // On a light page only strong colour reads as light; pale tones vanish.
        val haze = if (dark) look.glowDeep else look.accentEnd
        softLight(haze, (if (dark) 0.5f else 0.62f) * light, from, size.width * (1.25f + 0.3f * loudness()))
        softLight(look.accentStart, (if (dark) 0.16f else 0.26f) * light, from, size.width * (0.85f + 0.3f * loudness()))
    }
}

/**
 * Drops of light that rise, sink and melt into each other like the wax in a lava lamp. They move
 * by themselves; a voice makes them a little faster and clearly brighter.
 */
@Composable
internal fun LavaLight(loudness: () -> Float, share: () -> Float = { 1f }) {
    if (calmStyle) return
    val look = LocalLook.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val loud by rememberUpdatedState(loudness)
    val visible by rememberUpdatedState(share)
    val lamp = remember { createLamp() }

    // Time runs faster with the voice. Adding it up frame by frame avoids any jump in position.
    var time by remember { mutableFloatStateOf(40f) }
    LaunchedEffect(Unit) {
        // Stands still, and costs nothing, while it can't be seen.
        snapshotFlow { visible() > 0f }.collectLatest { seen ->
            var last = 0L
            while (seen) {
                withFrameNanos { now ->
                    val passed = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.1f)
                    last = now
                    time += passed * (0.6f + 0.9f * loud())
                }
            }
        }
    }

    Canvas(Modifier.fillMaxSize()) {
        val amount = share()
        if (amount <= 0f) return@Canvas
        val glow = ((if (dark) 0.54f else 0.66f) * (1f + 0.85f * loudness())).coerceAtMost(0.96f) * amount
        if (lamp == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            simpleLava(look, time, glow)
        } else {
            drawLava(lamp as RuntimeShader, look, time, glow)
        }
    }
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
private fun DrawScope.drawLava(lamp: RuntimeShader, look: Look, time: Float, glow: Float) {
    lamp.setFloatUniform("size", size.width, size.height)
    lamp.setFloatUniform("time", time)
    lamp.setFloatUniform("glow", glow)
    lamp.setColorUniform("first", look.accentStart.toArgb())
    lamp.setColorUniform("second", look.accentEnd.toArgb())
    drawRect(ShaderBrush(lamp))
}

/** The same drops drawn as plain soft lights, for Android versions before 13. */
private fun DrawScope.simpleLava(look: Look, time: Float, glow: Float) {
    for (i in 0 until 6) {
        val center = Offset(
            size.width * (0.5f + 0.36f * sin(time * (0.13f + 0.021f * i) + i * 2.3f)),
            size.height * (0.5f + 0.5f * sin(time * (0.10f + 0.017f * i) + i * 1.9f)),
        )
        val color: Color = if (i % 2 == 0) look.accentStart else look.accentEnd
        softLight(color, glow, center, size.width * (0.5f + 0.1f * sin(i * 2.7f + time * 0.16f)))
    }
}

private const val LAVA = """
uniform float2 size;
uniform float time;
uniform float glow;
layout(color) uniform half4 first;
layout(color) uniform half4 second;

half4 main(float2 p) {
    float2 at = p / size.x;
    float tall = size.y / size.x;
    float field = 0.0;
    float tone = 0.0;
    for (int i = 0; i < 6; i++) {
        float n = float(i);
        // Each blob rises and sinks at its own pace and sways a little on the way.
        float2 c = float2(
            0.5 + 0.36 * sin(time * (0.13 + 0.021 * n) + n * 2.3),
            tall * (0.5 + 0.5 * sin(time * (0.10 + 0.017 * n) + n * 1.9)));
        float r = 0.25 + 0.07 * sin(n * 2.7 + time * 0.16);
        float2 d = at - c;
        d.y *= 0.86;
        float w = exp(-pow(dot(d, d) / (r * r), 0.8));
        field += w;
        tone += w * fract(n * 0.41);
    }
    // Soft everywhere, yet blobs that meet pull together into one, as wax does.
    float body = smoothstep(0.12, 1.8, field);
    float light = (0.6 * body + 0.4 * (1.0 - exp(-0.9 * field))) * glow;
    // A trace of noise keeps the dark gradients from showing bands.
    float grain = fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - 0.5;
    light = clamp(light + grain * 0.012, 0.0, 1.0);
    half3 color = mix(first.rgb, second.rgb, half(clamp(tone / max(field, 0.001), 0.0, 1.0)));
    return half4(color * half(light), half(light));
}
"""
