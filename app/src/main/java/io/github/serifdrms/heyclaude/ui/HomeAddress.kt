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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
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
    // A short link that only Maps can read. Nothing is saved until the address is here.
    var link by rememberSaveable { mutableStateOf<String?>(null) }
    var sentToMaps by rememberSaveable { mutableStateOf(false) }
    var found by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    fun enter(text: String) {
        draft = text.take(MAX_INPUT)
        unclear = false
        link = null
        found = false
    }

    fun clipboard(): String? {
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
        return clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.ifEmpty { null }
    }

    // Back from Maps, where the address was copied: take it over, but let the user look before saving.
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) {
        if (!focused || !sentToMaps) return@LaunchedEffect
        val place = clipboard()?.let(HomePlace::read) ?: return@LaunchedEffect
        if (HomePlace.isLink(place)) return@LaunchedEffect
        sentToMaps = false
        enter(place)
        found = true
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
            sentToMaps = false
            return
        }
        draft = place
        focus.clearFocus()
        editing = false
        found = false
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onSave(place)
    }

    val face = when {
        !editing -> AddressFace.SAVED
        link != null -> AddressFace.LINK
        else -> AddressFace.FIELD
    }
    Swap(face) { shown ->
        when (shown) {
            AddressFace.SAVED -> LabelAndAction({ place ->
                Row(place, verticalAlignment = Alignment.CenterVertically) {
                    Badge(R.drawable.ic_check)
                    Spacer(Modifier.width(Space.medium))
                    Label(
                        if (HomePlace.isPoint(saved)) stringResource(R.string.home_point, saved.replace(",", ", ")) else saved,
                        stringResource(R.string.home_address_saved),
                        Modifier.weight(1f),
                    )
                }
            }) { place ->
                PillButton(
                    stringResource(R.string.home_change),
                    {
                        enter(saved)
                        editing = true
                    },
                    place,
                )
            }
            AddressFace.LINK -> LinkSteps(
                onOpen = {
                    link?.let { sentToMaps = HomeCommand.showLink(context, it) }
                    if (!sentToMaps) Toast.makeText(context, R.string.command_no_app, Toast.LENGTH_LONG).show()
                },
                onPaste = { clipboard()?.let { enter(it) } },
                onType = { enter("") },
            )
            AddressFace.FIELD -> Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
                LabelledField(stringResource(R.string.home_address)) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = ::enter,
                        isError = unclear,
                        trailingIcon = {
                            IconButton(onClick = { clipboard()?.let { enter(it) } }) {
                                Icon(painterResource(R.drawable.ic_paste), contentDescription = stringResource(R.string.home_paste))
                            }
                        },
                        placeholder = { Text(stringResource(R.string.home_address_example)) },
                        supportingText = {
                            Text(
                                stringResource(
                                    when {
                                        unclear -> R.string.home_bad_link
                                        found -> R.string.home_link_found
                                        else -> R.string.home_address_note
                                    },
                                ),
                            )
                        },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        singleLine = true,
                        modifier = it,
                    )
                }
                PillButton(
                    stringResource(R.string.home_save), { save() }, Modifier.fillMaxWidth(), main = true, enabled = draft.isNotBlank(),
                )
                if (saved.isNotBlank()) {
                    PillButton(stringResource(R.string.cancel), { editing = false }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** The saved place, what to do with a short link, or the field to type in. */
private enum class AddressFace { SAVED, LINK, FIELD }

/** What to do with a short link, in place of the field, so nobody takes it for saved. */
@Composable
private fun LinkSteps(onOpen: () -> Unit, onPaste: () -> Unit, onType: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
        Label(stringResource(R.string.home_link), stringResource(R.string.home_link_desc), icon = R.drawable.ic_info)
        PillButton(
            stringResource(R.string.home_link_open), onOpen, Modifier.fillMaxWidth(), main = true, icon = R.drawable.ic_navigation,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            PillButton(stringResource(R.string.home_paste), onPaste, Modifier.weight(1f))
            PillButton(stringResource(R.string.home_link_type), onType, Modifier.weight(1f))
        }
    }
}
