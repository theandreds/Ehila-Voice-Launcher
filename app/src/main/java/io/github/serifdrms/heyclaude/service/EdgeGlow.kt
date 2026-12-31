package io.github.serifdrms.heyclaude.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.input.InputManager
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.RoundedCorner
import android.view.View
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.toArgb
import io.github.serifdrms.heyclaude.ui.theme.LookChoice
import kotlin.math.sin

/**
 * Light around the edge of the screen, above whatever app is open: it comes up when the phrase is
 * heard and, if wanted, stays while the user speaks to Claude. It goes when Claude lets go of the
 * microphone or starts to answer, and after a few seconds in any case: Android doesn't tell when
 * somebody stops speaking to another app.
 *
 * It only shows light. Touches go through it, and it never sees what is on the screen. Android
 * keeps it below the lock screen. Use it on the main thread.
 */
class EdgeGlow(private val context: Context) {

    private val main = Handler(Looper.getMainLooper())
    private val windows = context.getSystemService(WindowManager::class.java)
    private var view: GlowView? = null
    private var follows = false
    private var othersRecord = false
    private var recordingSince = 0L
    private var players = 0
    private val audio = context.getSystemService(AudioManager::class.java)
    private val fade = Runnable { hide() }

    // Claude answers: whoever was speaking has finished.
    private val playback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
            val now = configs.size
            val settled = SystemClock.elapsedRealtime() - recordingSince > SETTLE_MS
            if (othersRecord && settled && now > players) hide() else players = now
        }
    }

    /** Lights up. With [follow] it waits for Claude to start listening and stays until it is done. */
    fun show(follow: Boolean) {
        if (!isAllowed(context)) return
        stopFollowing()
        if (follow) audio.registerAudioPlaybackCallback(playback, main)
        follows = follow
        val glow = view ?: add() ?: return
        glow.calm = false
        glow.fadeTo(1f, FADE_IN_MS)
        fadeAfter(if (follow) WAIT_FOR_CLAUDE_MS else FLASH_MS)
    }

    /** Tells whether another app is recording. After the phrase was heard, that is Claude. */
    fun onMicUsage(others: Boolean) {
        if (view == null || !follows || others == othersRecord) return
        othersRecord = others
        view?.calm = others
        if (others) {
            recordingSince = SystemClock.elapsedRealtime()
            players = audio.activePlaybackConfigurations.size
            fadeAfter(LONGEST_MS)
        } else {
            // While it opens, Claude may let go of the microphone and take it again.
            val settled = SystemClock.elapsedRealtime() - recordingSince > SETTLE_MS
            fadeAfter(if (settled) 0 else SETTLE_MS)
        }
    }

    private fun stopFollowing() {
        if (follows) audio.unregisterAudioPlaybackCallback(playback)
        follows = false
        othersRecord = false
    }

    fun hide() {
        main.removeCallbacks(fade)
        stopFollowing()
        view?.fadeTo(0f, FADE_OUT_MS) { remove() }
    }

    /** At once, for example because the screen goes off. */
    fun remove() {
        main.removeCallbacks(fade)
        stopFollowing()
        view?.let { runCatching { windows.removeViewImmediate(it) } }
        view = null
    }

    private fun fadeAfter(millis: Long) {
        main.removeCallbacks(fade)
        main.postDelayed(fade, millis)
    }

    private fun add(): GlowView? {
        val (first, second) = LookChoice.accentColors(context)
        val glow = GlowView(context, first.toArgb(), second.toArgb())
        return try {
            windows.addView(glow, layout())
            glow.also { view = it }
        } catch (e: RuntimeException) {
            Log.w("EdgeGlow", "Could not light the edge", e)
            null
        }
    }

    private fun layout() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
        } else {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Anything more solid than this would make Android block touches on the app below.
            alpha = context.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch
        }
    }

    companion object {
        private const val FADE_IN_MS = 260L
        private const val FADE_OUT_MS = 400L
        private const val FLASH_MS = 1_700L
        private const val WAIT_FOR_CLAUDE_MS = 6_000L
        private const val SETTLE_MS = 1_500L
        private const val LONGEST_MS = 12_000L

        @SuppressLint("StaticFieldLeak") // Holds only the application, which lives as long.
        private var preview: EdgeGlow? = null

        /** Android only lets an app draw above others with this permission. */
        fun isAllowed(context: Context): Boolean = Settings.canDrawOverlays(context)

        /** Lights up for a moment, to show what it looks like. */
        fun preview(context: Context) {
            val glow = preview ?: EdgeGlow(context.applicationContext).also { preview = it }
            glow.show(follow = false)
        }
    }
}

/** Draws the light. [calm] slows it down for the long while that Claude is listening. */
@SuppressLint("ViewConstructor") // Never inflated from a layout.
private class GlowView(context: Context, private val first: Int, private val second: Int) : View(context) {

    var calm = false
    private var strength = 0f
    private var animator: ValueAnimator? = null
    private val reach = 46f * resources.displayMetrics.density
    private val paint = Paint()
    private val shader: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) createShader() else null

    fun fadeTo(target: Float, millis: Long, then: () -> Unit = {}) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(strength, target).apply {
            duration = millis
            addUpdateListener {
                strength = it.animatedValue as Float
                invalidate()
                if (it.animatedFraction >= 1f) post(then)
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val time = SystemClock.uptimeMillis() % 1_000_000 / 1_000f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
            drawShader(canvas, shader as RuntimeShader, time)
        } else {
            drawEdges(canvas, time)
        }
        // The slow drift needs far fewer pictures per second than coming and going.
        if (calm) postInvalidateDelayed(CALM_FRAME_MS) else postInvalidateOnAnimation()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun createShader(): RuntimeShader? = try {
        RuntimeShader(GLOW).apply {
            setColorUniform("first", first)
            setColorUniform("second", second)
            setFloatUniform("reach", reach)
        }
    } catch (e: IllegalArgumentException) {
        Log.w("EdgeGlow", "This phone can't run the shader", e)
        null
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawShader(canvas: Canvas, glow: RuntimeShader, time: Float) {
        val corner = rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
        glow.setFloatUniform("size", width.toFloat(), height.toFloat())
        glow.setFloatUniform("corner", corner.toFloat())
        glow.setFloatUniform("time", time)
        glow.setFloatUniform("strength", strength)
        paint.shader = glow
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }

    /** Four plain gradients, for Android versions before 13. */
    private fun drawEdges(canvas: Canvas, time: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        val depth = reach * (0.8f + 0.2f * sin(time * 1.6f))
        fun edge(color: Int, x: Float, y: Float, toX: Float, toY: Float) {
            paint.shader = LinearGradient(x, y, toX, toY, color, color and 0xFFFFFF, Shader.TileMode.CLAMP)
            paint.alpha = (200 * strength).toInt()
            canvas.drawRect(minOf(x, toX), minOf(y, toY), maxOf(if (x == toX) w else x, toX), maxOf(if (y == toY) h else y, toY), paint)
        }
        edge(first, 0f, 0f, 0f, depth)
        edge(second, 0f, h, 0f, h - depth)
        edge(first, 0f, 0f, depth, 0f)
        edge(second, w, 0f, w - depth, 0f)
    }

    private companion object {
        const val CALM_FRAME_MS = 40L

        const val GLOW = """
uniform float2 size;
uniform float corner;
uniform float reach;
uniform float time;
uniform float strength;
layout(color) uniform half4 first;
layout(color) uniform half4 second;

half4 main(float2 p) {
    // How far it is to the edge of the screen, following its round corners.
    float2 q = abs(p - size * 0.5) - size * 0.5 + corner;
    float d = corner - length(max(q, 0.0)) - min(max(q.x, q.y), 0.0);
    d = max(d, 0.0);
    if (d > reach * 2.4) return half4(0.0);
    float2 c = p / size - 0.5;
    float turn = atan(c.y, c.x);
    // Waves of light that wander around the screen.
    float wide = reach * (0.34 + 0.13 * sin(turn * 3.0 - time * 1.5) + 0.07 * sin(turn * 5.0 + time * 1.1));
    float haze = exp(-d / wide) * smoothstep(reach * 2.4, reach, d);
    float rim = exp(-d * d / (reach * reach * 0.006));
    float light = clamp(haze * 0.85 + rim * 0.55, 0.0, 1.0) * strength;
    half3 color = mix(first.rgb, second.rgb, half(0.5 + 0.5 * sin(turn * 2.0 + time * 0.9)));
    return half4(color * half(light), half(light));
}
"""
    }
}
