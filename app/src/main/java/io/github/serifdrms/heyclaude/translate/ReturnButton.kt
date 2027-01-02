package io.github.serifdrms.heyclaude.translate

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.service.EdgeGlow
import io.github.serifdrms.heyclaude.ui.theme.LookChoice

/** A small button above Claude that leads back, and a cross to call it off. It sees nothing of what is below. */
class ReturnButton(private val context: Context) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private var view: View? = null

    /** Without the permission to draw above other apps there is none; the way back is then the list of recent apps. */
    fun show(onReturn: () -> Unit, onCancel: () -> Unit) {
        remove()
        if (!EdgeGlow.isAllowed(context)) return
        val button = build(onReturn, onCancel)
        try {
            windows.addView(button, layout())
            view = button
        } catch (e: RuntimeException) {
            Log.w("ReturnButton", "Could not show the way back", e)
        }
    }

    fun remove() {
        view?.let { runCatching { windows.removeViewImmediate(it) } }
        view = null
    }

    @SuppressLint("SetTextI18n") // The cross is a sign, and has a description.
    private fun build(onReturn: () -> Unit, onCancel: () -> Unit): View {
        val (first, second) = LookChoice.accentColors(context)
        val ink = if (first.luminance() + second.luminance() > 0.6f) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        fun part(label: String, sides: Int, action: () -> Unit) = TextView(context).apply {
            text = label
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(ink)
            gravity = Gravity.CENTER
            minHeight = dp(48)
            minWidth = dp(48)
            setPadding(dp(sides), 0, dp(sides), 0)
            setOnClickListener { action() }
        }
        return LinearLayout(context).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(first.toArgb(), second.toArgb()))
                .apply { cornerRadius = dp(24).toFloat() }
            addView(part(context.getString(R.string.translation_return), 20, onReturn))
            addView(part("✕", 12, onCancel).apply { contentDescription = context.getString(R.string.cancel) })
        }
    }

    private fun layout() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
    ).apply {
        // Below Claude's title, clear of its text field and of the buttons under the answer.
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        y = dp(72)
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
}
