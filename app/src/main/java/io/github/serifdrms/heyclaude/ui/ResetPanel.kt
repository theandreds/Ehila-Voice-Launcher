package io.github.serifdrms.heyclaude.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.VoiceCommands
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.ui.theme.LookChoice
import io.github.serifdrms.heyclaude.wakeword.PersonalStore

/** Puts every option back to how it was after installing. Asks first; trained phrases stay unless chosen. */
@Composable
internal fun ResetPanel(onReset: () -> Unit) {
    val context = LocalContext.current
    var asking by remember { mutableStateOf(false) }

    Panel {
        Entry {
            ActionRow(
                R.drawable.ic_reset,
                stringResource(R.string.reset_title),
                stringResource(R.string.reset_desc),
                onClick = { asking = true },
            )
        }
    }
    if (!asking) return

    var phrasesToo by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalEntrances provides false) {
        AlertDialog(
            onDismissRequest = { asking = false },
            icon = { Icon(painterResource(R.drawable.ic_reset), contentDescription = null) },
            title = { Text(stringResource(R.string.reset_question)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(stringResource(R.string.reset_explain), style = MaterialTheme.typography.bodyMedium)
                    ToggleRow(
                        stringResource(R.string.reset_phrases), stringResource(R.string.reset_phrases_desc),
                        phrasesToo, R.drawable.ic_delete,
                    ) { phrasesToo = it }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        asking = false
                        AppSettings(context).reset()
                        if (phrasesToo) {
                            PersonalStore(context).deleteAll()
                            VoiceCommands.forgetAll(context)
                        }
                        LookChoice.reload(context)
                        onReset()
                        resetLanguage(context)
                    },
                ) { Text(stringResource(R.string.reset_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
