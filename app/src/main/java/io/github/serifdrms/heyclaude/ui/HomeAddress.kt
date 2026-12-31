package io.github.serifdrms.heyclaude.ui

import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.HomeCommand
import io.github.serifdrms.heyclaude.launch.HomePlace

private const val MAX_INPUT = 3_000 // Links from the Maps website are long.

/** Shows the saved place, or the field to enter an address, coordinates or a Google Maps link. */
@Composable
internal fun HomeAddress(saved: String, onSave: (String) -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var editing by rememberSaveable { mutableStateOf(saved.isBlank()) }
    var draft by rememberSaveable { mutableStateOf(saved) }
    var unclear by rememberSaveable { mutableStateOf(false) }
    // A short link that only Maps can read.
    var link by rememberSaveable { mutableStateOf<String?>(null) }

    fun enter(text: String) {
        draft = text.take(MAX_INPUT)
        unclear = false
        link = null
    }

    fun save() {
        if (draft.isBlank()) return
        val place = HomePlace.read(draft)
        if (place == null) {
            unclear = true
            return
        }
        if (HomePlace.isLink(place)) {
            focus.clearFocus()
            link = place
            return
        }
        draft = place
        focus.clearFocus()
        editing = false
        onSave(place)
    }

    if (!editing) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(
                if (HomePlace.isPoint(saved)) stringResource(R.string.home_point, saved.replace(",", ", ")) else saved,
                stringResource(R.string.home_address_saved),
                Modifier.weight(1f),
                R.drawable.ic_home,
            )
            Spacer(Modifier.width(12.dp))
            PillButton(stringResource(R.string.home_change), { editing = true })
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = draft,
            onValueChange = { enter(it) },
            isError = unclear,
            trailingIcon = {
                IconButton(
                    onClick = {
                        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
                        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)
                        if (!text.isNullOrBlank()) enter(text.toString().trim())
                    },
                ) {
                    Icon(painterResource(R.drawable.ic_paste), contentDescription = stringResource(R.string.home_paste))
                }
            },
            label = { Text(stringResource(R.string.home_address)) },
            placeholder = { Text(stringResource(R.string.home_address_example)) },
            supportingText = { Text(stringResource(if (unclear) R.string.home_bad_link else R.string.home_address_note)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        link?.let { short ->
            Label(stringResource(R.string.home_link), stringResource(R.string.home_link_desc), icon = R.drawable.ic_info)
            PillButton(
                stringResource(R.string.home_link_open),
                {
                    if (!HomeCommand.showLink(context, short)) {
                        Toast.makeText(context, R.string.command_no_app, Toast.LENGTH_LONG).show()
                    }
                },
                Modifier.fillMaxWidth(),
                icon = R.drawable.ic_navigation,
            )
        }
        PillButton(
            stringResource(R.string.home_save), { save() }, Modifier.fillMaxWidth(), enabled = draft.isNotBlank() && link == null,
        )
    }
}
