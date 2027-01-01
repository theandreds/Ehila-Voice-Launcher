package io.github.serifdrms.heyclaude.ui

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import io.github.serifdrms.heyclaude.ui.theme.Look

/*
 * Depth: light falls from above. What lies on the page casts a soft shadow below it and catches
 * the light along its upper edge; what is set into the page is darker along that edge.
 */

private val Look.dark: Boolean get() = background.luminance() < 0.5f

/** On a light page the shadow takes a little of the accent, because grey would look dirty there. */
private val Look.shade: Color
    get() = if (dark) Color.Black.copy(alpha = 0.62f) else lerp(accentStart, Color.Black, 0.62f).copy(alpha = 0.24f)

/**
 * The shadow of something that lies [height] above the page; filled accents cast one in their own
 * [color]. Goes before any clipping. Nothing is drawn inside the shape, since cards are translucent.
 */
@Composable
internal fun Modifier.lifted(shape: Shape, height: Dp = 7.dp, color: Color = LocalLook.current.shade): Modifier =
    drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val paint = blurPaint(color, height.toPx() * 1.7f)
        onDrawBehind {
            clipPath(path, ClipOp.Difference) { shadow(path, paint, height.toPx() * 0.8f) }
        }
    }

/** Sets something into the page, such as the track of a switch. Goes after its background. */
@Composable
internal fun Modifier.inset(shape: Shape, depth: Dp = 2.dp): Modifier {
    val look = LocalLook.current
    val shade = if (look.dark) look.shade else look.shade.copy(alpha = 0.3f)
    return drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val paint = blurPaint(shade, depth.toPx() * 1.5f).apply {
            style = Paint.Style.STROKE
            strokeWidth = depth.toPx() * 2
        }
        onDrawBehind {
            clipPath(path) { shadow(path, paint, depth.toPx() * 0.7f) }
        }
    }
}

/** The light that falls on the upper part of a card. */
@Composable
internal fun Modifier.sheen(): Modifier {
    val light = Color.White.copy(alpha = if (LocalLook.current.dark) 0.055f else 0.5f)
    return drawWithCache {
        val reach = minOf(size.height, 120.dp.toPx())
        val brush = Brush.verticalGradient(listOf(light, light.copy(alpha = 0f)), endY = reach)
        onDrawBehind { drawRect(brush) }
    }
}

/** The light on something filled with a strong colour: brighter at the top, a little deeper below. */
@Composable
internal fun Modifier.gloss(shape: Shape): Modifier = drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val brush = glossBrush(0f, size.height)
    onDrawBehind { drawPath(path, brush) }
}

internal fun glossBrush(top: Float, bottom: Float) = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.26f),
    0.5f to Color.White.copy(alpha = 0f),
    1f to Color.Black.copy(alpha = 0.1f),
    startY = top,
    endY = bottom,
)

/** The edge of a card, brightest at the top where the light meets it. */
@Composable
internal fun litEdge(): BorderStroke {
    val look = LocalLook.current
    return remember(look) {
        val (top, bottom) = if (look.dark) 0.2f to 0.04f else 1f to 0.35f
        BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = top), Color.White.copy(alpha = bottom))))
    }
}

private fun blurPaint(color: Color, blur: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color.toArgb()
    maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
}

private fun DrawScope.shadow(path: Path, paint: Paint, drop: Float) = drawIntoCanvas {
    val canvas = it.nativeCanvas
    canvas.save()
    canvas.translate(0f, drop)
    canvas.drawPath(path.asAndroidPath(), paint)
    canvas.restore()
}
