package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R

/**
 * What to look for in the Quick Settings panel: the icon, bright when on and dim when off. Every
 * phone draws its tiles differently, so this keeps to what they have in common.
 */
@Composable
internal fun TilePreview(active: Boolean, inPanel: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val circle by animateColorAsState(
        if (active) scheme.onSurface else scheme.surfaceContainerHighest, tween(350), label = "tile",
    )
    val icon by animateColorAsState(
        if (active) scheme.surface else scheme.onSurfaceVariant, tween(350), label = "tile icon",
    )
    // Faded out as a whole while the tile isn't in the panel, so it reads as switched off.
    val presence = animateFloatAsState(if (inPanel) 1f else 0.3f, tween(350), label = "tile presence")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 7.dp)
            .graphicsLayer { alpha = presence.value },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(60.dp)
                .background(circle, CircleShape),
        ) {
            Icon(
                painterResource(R.drawable.ic_logo),
                contentDescription = null,
                tint = icon,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.width(16.dp))
        AnimatedContent(
            active,
            transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) },
            label = "tile state",
            modifier = Modifier.weight(1f),
        ) { on ->
            Label(
                stringResource(if (on) R.string.tile_look_on else R.string.tile_look_off),
                stringResource(R.string.tile_look_note),
            )
        }
    }
}
