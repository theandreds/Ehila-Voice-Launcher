package io.github.serifdrms.heyclaude.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R

/**
 * Says on the first screen that nothing heard leaves the phone. Plain quiet text and not a card, so
 * that it doesn't compete with what can be switched on the home page. The settings explain it.
 */
@Composable
internal fun PrivacyNote(modifier: Modifier = Modifier) {
    val quiet = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.small),
        modifier = modifier.padding(horizontal = Space.large),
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
}
