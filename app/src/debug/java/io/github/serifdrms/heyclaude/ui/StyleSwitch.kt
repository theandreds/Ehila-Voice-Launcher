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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R

/** Beside the navigation of Ehilà Test: one tap flips between the current bar and the one with keys. */
@Composable
internal fun StyleSwitch(keys: Boolean, modifier: Modifier, onKeys: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .lifted(CircleShape, 4.dp)
            .clip(CircleShape)
            .background(scheme.surfaceContainerHigh)
            .border(litEdge(), CircleShape)
            .toggleable(value = keys, role = Role.Switch, onValueChange = onKeys),
    ) {
        Icon(
            painterResource(R.drawable.ic_layers), stringResource(R.string.bar_of_keys),
            tint = scheme.onSurface, modifier = Modifier.size(20.dp),
        )
    }
}
