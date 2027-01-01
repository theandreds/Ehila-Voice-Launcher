package io.github.serifdrms.heyclaude.ui

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import kotlin.math.abs

/**
 * The second navigation bar, for now only in Ehilà Test: one solid bar cut into keys by thin
 * grooves. The key of the open page is pressed in and its symbol lit, brighter with the voice.
 * While swiping, one key comes up as the next goes down.
 */
@Composable
internal fun KeyBar(
    pager: PagerState,
    loudness: State<Float>,
    marks: TourMarks,
    modifier: Modifier,
    onSelect: (Int) -> Unit,
) {
    val look = LocalLook.current
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val dark = look.background.luminance() < 0.5f
    val shape = RoundedCornerShape(14.dp)
    val weave = remember { weave() }

    val top = if (dark) lerp(scheme.surfaceContainerHighest, Color.White, 0.06f) else Color.White
    val bottom = if (dark) lerp(scheme.surfaceContainerHigh, Color.Black, 0.1f) else scheme.surfaceContainerHighest
    val groove = if (dark) Color.Black.copy(alpha = 0.75f) else lerp(look.accentStart, Color.Black, 0.6f).copy(alpha = 0.28f)
    val ridge = Color.White.copy(alpha = if (dark) 0.1f else 0.9f)
    val well = if (dark) scheme.surfaceContainer else lerp(scheme.surfaceContainerHighest, look.accentStart, 0.1f)
    // White light only shows on a dark key; on a light one the theme's own colour takes its place.
    val lit = if (dark) Color.White else scheme.primary
    val halo = if (dark) lerp(look.accentEnd, Color.White, 0.5f) else look.accentEnd

    Row(
        modifier = modifier
            .lifted(shape, 9.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .drawBehind { drawRect(weave, alpha = if (dark) 1f else 0.45f) }
            .drawWithContent {
                drawContent()
                // The edge that catches the light, just inside the outline.
                val line = 1.dp.toPx()
                drawRect(ridge, Offset(0f, line), Size(size.width, line))
            }
            .border(1.dp, groove, shape),
    ) {
        Pages.forEachIndexed { index, (icon, label) ->
            // 1 when this page is fully open, 0 when another one is, and in between while swiping.
            val pressed = { (1f - abs(pager.currentPage + pager.currentPageOffsetFraction - index)).coerceIn(0f, 1f) }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .then(if (index == 1) Modifier.mark(marks, TourStop.VOICE) else Modifier)
                    .size(74.dp, 62.dp)
                    .selectable(selected = pager.targetPage == index, role = Role.Tab) {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelect(index)
                    },
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = pressed() }
                        .background(well)
                        .inset(RectangleShape, 2.5.dp),
                )
                if (index > 0) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawBehind {
                                val line = 1.dp.toPx()
                                drawRect(groove, size = Size(line * 1.5f, size.height))
                                drawRect(ridge, Offset(line * 1.5f, 0f), Size(line, size.height), alpha = 1f - pressed())
                            },
                    )
                }
                val painter = painterResource(icon)
                Icon(
                    painter, contentDescription = stringResource(label), tint = scheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { alpha = 1f - pressed() },
                )
                // Older Android versions can't blur; there a round light does.
                val blurs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = pressed() }
                        .drawBehind {
                            val glow = (if (blurs) 0.16f else 0.4f) + 0.4f * loudness.value
                            softLight(halo, glow.coerceAtMost(0.8f), center, size.height * 0.62f)
                        },
                ) {
                    if (blurs) {
                        Icon(painter, null, tint = halo, modifier = Modifier.blur(7.dp, BlurredEdgeTreatment.Unbounded))
                    }
                    Icon(painter, null, tint = lit)
                }
            }
        }
    }
}

/** A barely visible diagonal weave, as on a piece of cloth or brushed metal. */
private fun weave(): Brush {
    val side = 6
    val bright = Color.White.copy(alpha = 0.05f).toArgb()
    val shade = Color.Black.copy(alpha = 0.1f).toArgb()
    val pixels = IntArray(side * side) { i ->
        when ((i % side + i / side) % side) {
            0, 1 -> bright
            3, 4 -> shade
            else -> 0
        }
    }
    val tile = Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
    return ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
}
