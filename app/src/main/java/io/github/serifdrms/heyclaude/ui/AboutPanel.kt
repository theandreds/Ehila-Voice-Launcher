package io.github.serifdrms.heyclaude.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import io.github.serifdrms.heyclaude.BuildConfig
import io.github.serifdrms.heyclaude.R

private const val AUTHOR = "andreds"

/** Who made the app, how it treats the voice, and what it is built on. */
@Composable
internal fun AboutPanel() {
    Panel {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.tiny),
            modifier = Modifier.fillMaxWidth().padding(vertical = Space.large),
        ) {
            Icon(
                painterResource(R.drawable.ic_logo_mic),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .enter(Entrance.POP)
                    .size(48.dp),
            )
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = Space.tiny),
            )
            Text(
                stringResource(R.string.footer_author, AUTHOR),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Fact(R.drawable.ic_lock, R.string.about_privacy, R.string.footer_privacy)
        Fact(R.drawable.ic_info, R.string.about_unofficial, R.string.footer_unofficial)
        Fact(R.drawable.ic_code, R.string.about_source, R.string.footer_credit)
    }
}

@Composable
private fun Fact(@DrawableRes icon: Int, @StringRes title: Int, @StringRes text: Int) {
    Entry { Label(stringResource(title), stringResource(text), Modifier.enter(Entrance.SLIDE), icon) }
}
