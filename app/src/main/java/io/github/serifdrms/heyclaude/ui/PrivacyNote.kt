package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R

/**
 * Says on the first screen that nothing heard leaves the phone; tapping it explains how. Plain quiet
 * text and not a card, so that it doesn't compete with what can be switched on the home page.
 */
@Composable
internal fun PrivacyNote(modifier: Modifier = Modifier) {
    val quiet = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
    var open by rememberSaveable { mutableStateOf(false) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .centredOnOpening(open.takeIf { it })
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                onClickLabel = stringResource(if (open) R.string.collapse else R.string.expand),
                role = Role.Button,
            ) { open = !open }
            .padding(horizontal = Space.large),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.small),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .padding(vertical = Space.small),
        ) {
            Icon(
                painterResource(R.drawable.ic_lock),
                contentDescription = null,
                tint = quiet,
                modifier = Modifier.size(14.dp),
            )
            Text(
                stringResource(R.string.privacy_short),
                style = MaterialTheme.typography.labelMedium,
                color = quiet,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        AnimatedVisibility(open) {
            Text(
                stringResource(R.string.privacy_long),
                style = MaterialTheme.typography.bodySmall,
                color = quiet,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Space.large),
            )
        }
    }
}
