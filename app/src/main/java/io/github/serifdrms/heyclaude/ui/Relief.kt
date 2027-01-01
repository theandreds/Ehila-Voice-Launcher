package io.github.serifdrms.heyclaude.ui

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import io.github.serifdrms.heyclaude.ui.theme.Relief

/** Whether the new style is showing. In the current one, nothing in this file draws anything. */
internal val calmStyle: Boolean
    @Composable get() = LocalLook.current.relief != null

/** Lets the surface stand out of the page, lit from the top left. Goes before any clipping. */
@Composable
internal fun Modifier.raised(shape: Shape, height: Dp = 6.dp): Modifier {
    val relief = LocalLook.current.relief ?: return this
    return drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val shadows = raisedShadows(relief, height.toPx())
        onDrawBehind { shadows(path) }
    }
}

/** Presses the surface into the page: shadow along its upper left edge, light along the lower right. */
@Composable
internal fun Modifier.sunken(shape: Shape, depth: Dp = 3.dp): Modifier {
    val relief = LocalLook.current.relief ?: return this
    return drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val move = depth.toPx()
        val shade = shadowPaint(relief.shade, move * 1.6f, line = move * 2)
        val light = shadowPaint(relief.light, move * 1.6f, line = move * 2)
        onDrawBehind {
            clipPath(path) {
                blurred(path, light, -move)
                blurred(path, shade, move)
            }
        }
    }
}

/** Draws the two shadows around a shape, and nothing inside it. Make it once, not in every frame. */
internal fun raisedShadows(relief: Relief, height: Float): DrawScope.(Path) -> Unit {
    val shade = shadowPaint(relief.shade, height * 1.8f)
    val light = shadowPaint(relief.light, height * 1.8f)
    return { path ->
        clipPath(path, ClipOp.Difference) {
            blurred(path, light, -height)
            blurred(path, shade, height)
        }
    }
}

private fun shadowPaint(color: Color, blur: Float, line: Float? = null) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color.toArgb()
    maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
    if (line != null) {
        style = Paint.Style.STROKE
        strokeWidth = line
    }
}

private fun DrawScope.blurred(path: Path, paint: Paint, move: Float) = drawIntoCanvas {
    val canvas = it.nativeCanvas
    canvas.save()
    canvas.translate(move, move)
    canvas.drawPath(path.asAndroidPath(), paint)
    canvas.restore()
}

/** Fading an element must not cut off the shadows around it, as it would by default. */
internal val fading: CompositingStrategy
    @Composable get() = if (calmStyle) CompositingStrategy.ModulateAlpha else CompositingStrategy.Auto
