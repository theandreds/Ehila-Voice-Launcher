package io.github.serifdrms.heyclaude.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import io.github.serifdrms.heyclaude.ui.Pace
import io.github.serifdrms.heyclaude.ui.withoutMotion
import kotlinx.coroutines.CancellationException

/** All the colours of the app. */
internal class Dress(val colors: ColorScheme, val look: Look, val dark: Boolean)

/**
 * Shows [content] in [chosen]. When that changes, a picture of the screen in the old colours fades
 * away over the new ones. Mixing the colours instead would rebuild the whole page on every frame.
 */
@Composable
internal fun Redress(chosen: Dress, content: @Composable (Dress) -> Unit) {
    var worn by remember { mutableStateOf(chosen) }
    val layer = rememberGraphicsLayer()
    var capturing by remember { mutableStateOf(false) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    val left = remember { Animatable(0f) }

    LaunchedEffect(chosen) {
        if (chosen !== worn) {
            if (!withoutMotion()) {
                capturing = true
                try {
                    // The first frame draws into the layer, the second one comes after it.
                    repeat(2) { withFrameNanos { } }
                    picture = layer.photograph()
                    left.snapTo(1f)
                } finally {
                    capturing = false
                }
            }
            worn = chosen
        }
        if (picture != null) {
            left.animateTo(0f, tween(Pace.SCREEN))
            picture = null
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .drawWithContent {
                fun paint() {
                    drawContent()
                    picture?.let { drawImage(it, alpha = left.value) }
                }
                if (capturing) {
                    layer.record { paint() }
                    drawLayer(layer)
                } else {
                    paint()
                }
            },
    ) { content(worn) }
}

/** Null if this phone can't do it; the colours then change at once. */
private suspend fun GraphicsLayer.photograph(): ImageBitmap? = try {
    toImageBitmap()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}
