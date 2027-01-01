package io.github.serifdrms.heyclaude.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import io.github.serifdrms.heyclaude.ui.theme.LookChoice

/** Beside the navigation of Ehilà Test: one tap flips between the current style and the new one. */
@Composable
internal fun StyleSwitch(modifier: Modifier) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .raised(CircleShape, 4.dp)
            .clip(CircleShape)
            .background(scheme.surfaceContainerHigh)
            .border(1.dp, LocalLook.current.hairline, CircleShape)
            .toggleable(value = LookChoice.newStyle(context), role = Role.Switch) { LookChoice.setNewStyle(context, it) },
    ) {
        Icon(painterResource(R.drawable.ic_layers), stringResource(R.string.style_new), tint = scheme.onSurface)
    }
}
