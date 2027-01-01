package io.github.serifdrms.heyclaude.ui

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.settings.AppSettings
import java.util.Calendar

/** Listen only between two times of the day. */
@Composable
internal fun HoursChoice(settings: AppSettings) {
    var on by remember { mutableStateOf(settings.hoursOn) }
    var from by remember { mutableIntStateOf(settings.hoursFrom) }
    var until by remember { mutableIntStateOf(settings.hoursUntil) }
    var choosingFrom by remember { mutableStateOf(false) }
    var choosingUntil by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ToggleRow(stringResource(R.string.hours_title), stringResource(R.string.hours_desc), on, R.drawable.ic_moon) {
            on = it
            settings.hoursOn = it
        }
        AnimatedVisibility(on) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp)) {
                PillButton(stringResource(R.string.hours_from, clock(from)), { choosingFrom = true })
                PillButton(stringResource(R.string.hours_until, clock(until)), { choosingUntil = true })
            }
        }
    }
    if (choosingFrom) {
        TimeDialog(from, onDismiss = { choosingFrom = false }) {
            from = it
            settings.hoursFrom = it
        }
    }
    if (choosingUntil) {
        TimeDialog(until, onDismiss = { choosingUntil = false }) {
            until = it
            settings.hoursUntil = it
        }
    }
}

/** Stop listening some time after the phone was last used. */
@Composable
internal fun IdleChoice(settings: AppSettings) {
    var on by remember { mutableStateOf(settings.idlePause) }
    var minutes by remember { mutableIntStateOf(settings.idleMinutes) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ToggleRow(stringResource(R.string.idle_title), stringResource(R.string.idle_desc), on, R.drawable.ic_battery) {
            on = it
            settings.idlePause = it
        }
        AnimatedVisibility(on) {
            Column(Modifier.padding(bottom = 7.dp)) {
                Text(stringResource(R.string.idle_label, minutes), style = MaterialTheme.typography.titleSmall)
                NumberSlider(
                    AppSettings.IDLE_STOPS, minutes,
                    onChange = { minutes = it }, onFinished = { settings.idleMinutes = minutes },
                )
            }
        }
    }
}

/** [minute] of the day, the way the phone writes times. */
@Composable
private fun clock(minute: Int): String {
    val time = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minute / 60)
        set(Calendar.MINUTE, minute % 60)
    }
    return DateFormat.getTimeFormat(LocalContext.current).format(time.time)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(minute: Int, onDismiss: () -> Unit, onChoose: (Int) -> Unit) {
    val state = rememberTimePickerState(
        initialHour = minute / 60,
        initialMinute = minute % 60,
        is24Hour = DateFormat.is24HourFormat(LocalContext.current),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            // The clock is taller than the screen when the phone lies on its side.
            Column(Modifier.verticalScroll(rememberScrollState())) { TimePicker(state) }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onChoose(state.hour * 60 + state.minute)
                },
            ) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
