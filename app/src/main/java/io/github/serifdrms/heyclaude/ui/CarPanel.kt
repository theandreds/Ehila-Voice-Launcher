package io.github.serifdrms.heyclaude.ui

import android.Manifest
import android.annotation.SuppressLint
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.launch.VoiceCommands
import io.github.serifdrms.heyclaude.open
import io.github.serifdrms.heyclaude.openStore
import io.github.serifdrms.heyclaude.service.CarMusic
import io.github.serifdrms.heyclaude.service.PairedDevice
import io.github.serifdrms.heyclaude.settings.AppSettings

private enum class CarFace { PERMISSION, NO_DEVICES, LIST, CHOSEN }

/** Which car is the user's, and what happens by itself in it. Car mode itself is switched on the home page. */
@SuppressLint("InlinedApi") // Before Android 12 the permission is never asked for.
@Composable
internal fun CarPanel(settings: AppSettings) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(CarMusic.maySeeDevices(context)) }
    var devices by remember { mutableStateOf(CarMusic.pairedDevices(context)) }
    var address by remember { mutableStateOf(settings.carAddress) }
    var automatic by remember { mutableStateOf(settings.carAuto) }
    var music by remember { mutableStateOf(settings.carMusic) }

    fun look() {
        allowed = CarMusic.maySeeDevices(context)
        devices = CarMusic.pairedDevices(context)
    }
    LifecycleResumeEffect(Unit) {
        look()
        onPauseOrDispose { }
    }
    val ask = rememberPermission(Manifest.permission.BLUETOOTH_CONNECT) { look() }
    val askIfNeeded = { on: Boolean -> if (on && !allowed) ask() }

    // Without the permission and a car neither switch can do anything, so until then they stay off.
    val ready = allowed && address != null
    val choice = @Composable {
        CarChoice(allowed, devices, address, settings.carName.orEmpty(), ask) {
            settings.chooseCar(it.address, it.name)
            address = it.address
        }
    }

    Panel {
        Entry {
            Column(Modifier.findable(Option.CAR_AUTO)) {
                ToggleRow(
                    stringResource(R.string.car_auto_title), stringResource(R.string.car_auto_desc),
                    automatic && ready, R.drawable.ic_bluetooth,
                ) {
                    automatic = it
                    settings.carAuto = it
                    askIfNeeded(it)
                }
                Unfolding(automatic, choice)
            }
        }
        Entry {
            Column(Modifier.findable(Option.CAR_MUSIC)) {
                CarMusicChoice(settings.carName.takeIf { ready }, music) {
                    music = it
                    settings.carMusic = it
                    askIfNeeded(it)
                }
                // The car is chosen in one place, and here only while the switch above isn't wanted.
                Unfolding(music && !automatic, choice)
            }
        }
    }
}

/** What belongs to a switch, below it. */
@Composable
private fun Unfolding(shown: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(shown, enter = unfold, exit = fold) {
        // The distance belongs to what unfolds, so that it grows along with it.
        Box(Modifier.padding(top = Space.large)) { content() }
    }
}

/** A permission, the paired devices, or only the car once it is chosen. */
@Composable
private fun CarChoice(
    allowed: Boolean, devices: List<PairedDevice>, address: String?, name: String, onAsk: () -> Unit, onChoose: (PairedDevice) -> Unit,
) {
    val context = LocalContext.current
    var choosing by rememberSaveable { mutableStateOf(address == null) }
    val face = when {
        !allowed -> CarFace.PERMISSION
        !choosing && address != null -> CarFace.CHOSEN
        devices.isEmpty() -> CarFace.NO_DEVICES
        else -> CarFace.LIST
    }
    Swap(face) { shown ->
        when (shown) {
            CarFace.PERMISSION -> SetupRow(
                R.drawable.ic_bluetooth, R.string.setup_nearby, stringResource(R.string.setup_nearby_desc),
                done = false, action = R.string.grant, onAction = onAsk,
            )
            CarFace.NO_DEVICES -> SetupRow(
                R.drawable.ic_bluetooth, R.string.car_music_none, stringResource(R.string.car_music_none_desc),
                done = false, action = R.string.open_settings,
            ) { context.open(Settings.ACTION_BLUETOOTH_SETTINGS) }
            CarFace.CHOSEN -> ChosenCar(name) { choosing = true }
            CarFace.LIST -> Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
                Label(stringResource(R.string.car_music_which), stringResource(R.string.car_music_which_desc))
                devices.forEach { device ->
                    ChoiceRow(device.name, null, selected = device.address == address, onClick = {
                        onChoose(device)
                        choosing = false
                    })
                }
            }
        }
    }
}

/** Music as soon as the phone connects to the [car], null before there is one: a switch, and what else is missing for it. */
@Composable
private fun CarMusicChoice(car: String?, wanted: Boolean, onSwitch: (Boolean) -> Unit) {
    val context = LocalContext.current
    val on = wanted && car != null
    var installed by remember { mutableStateOf(VoiceCommands.isAppInstalled(context, VoiceCommand.MUSIC)) }
    var overlay by remember { mutableStateOf(VoiceCommands.mayOpenFromBackground(context)) }
    LifecycleResumeEffect(Unit) {
        installed = VoiceCommands.isAppInstalled(context, VoiceCommand.MUSIC)
        overlay = VoiceCommands.mayOpenFromBackground(context)
        onPauseOrDispose { }
    }

    Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
        ToggleRow(
            stringResource(R.string.car_music_title),
            if (wanted && car != null) stringResource(R.string.car_music_with, car) else stringResource(R.string.car_music_desc),
            on, R.drawable.ic_music, onSwitch,
        )
        AnimatedVisibility(on && !(installed && overlay), enter = unfold, exit = fold) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
                if (!installed) {
                    SetupRow(
                        R.drawable.ic_music, R.string.app_spotify, stringResource(R.string.car_music_no_app),
                        done = false, action = R.string.open_store,
                    ) { VoiceCommand.MUSIC.app?.let(context::openStore) }
                }
                if (!overlay) {
                    SetupRow(
                        R.drawable.ic_layers, R.string.setup_overlay, stringResource(R.string.command_overlay_desc),
                        done = false, action = R.string.open_settings,
                    ) { context.open(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}") }
                }
            }
        }
    }
}

/** The car that was picked, and a button that brings the list back. */
@Composable
private fun ChosenCar(name: String, onChange: () -> Unit) {
    LabelAndAction({ place ->
        Row(place, verticalAlignment = Alignment.CenterVertically) {
            Badge(R.drawable.ic_check)
            Spacer(Modifier.width(Space.medium))
            Label(name, stringResource(R.string.car_music_yours), Modifier.weight(1f))
        }
    }) { place -> PillButton(stringResource(R.string.home_change), onChange, place) }
}
