package io.github.serifdrms.heyclaude.ui

import android.Manifest
import android.annotation.SuppressLint
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.launch.VoiceCommands
import io.github.serifdrms.heyclaude.open
import io.github.serifdrms.heyclaude.openStore
import io.github.serifdrms.heyclaude.service.CarMusic
import io.github.serifdrms.heyclaude.settings.AppSettings

/** Music as soon as the phone connects to the car: a switch, which car it is, and what is still missing for it. */
@SuppressLint("InlinedApi") // Before Android 12 the permission is never asked for.
@Composable
internal fun CarMusicChoice(settings: AppSettings) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(settings.carMusic) }
    var address by remember { mutableStateOf(settings.carAddress) }
    var allowed by remember { mutableStateOf(CarMusic.maySeeDevices(context)) }
    var devices by remember { mutableStateOf(CarMusic.pairedDevices(context)) }
    var installed by remember { mutableStateOf(VoiceCommands.isAppInstalled(context, VoiceCommand.MUSIC)) }
    var overlay by remember { mutableStateOf(VoiceCommands.mayOpenFromBackground(context)) }

    fun look() {
        allowed = CarMusic.maySeeDevices(context)
        devices = CarMusic.pairedDevices(context)
        installed = VoiceCommands.isAppInstalled(context, VoiceCommand.MUSIC)
        overlay = VoiceCommands.mayOpenFromBackground(context)
    }
    LifecycleResumeEffect(Unit) {
        look()
        onPauseOrDispose { }
    }
    val ask = rememberPermission(Manifest.permission.BLUETOOTH_CONNECT) { look() }

    Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
        val car = settings.carName.takeIf { on && address != null }
        ToggleRow(
            stringResource(R.string.car_music_title),
            if (car != null) stringResource(R.string.car_music_with, car) else stringResource(R.string.car_music_desc),
            on, R.drawable.ic_music,
        ) {
            on = it
            settings.carMusic = it
            if (it && !allowed) ask()
        }
        AnimatedVisibility(on, enter = unfold, exit = fold) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
                when {
                    !allowed -> SetupRow(
                        R.drawable.ic_bluetooth, R.string.setup_nearby, stringResource(R.string.setup_nearby_desc),
                        done = false, action = R.string.grant, onAction = ask,
                    )
                    devices.isEmpty() -> SetupRow(
                        R.drawable.ic_bluetooth, R.string.car_music_none, stringResource(R.string.car_music_none_desc),
                        done = false, action = R.string.open_settings,
                    ) { context.open(Settings.ACTION_BLUETOOTH_SETTINGS) }
                    else -> {
                        Label(stringResource(R.string.car_music_which), stringResource(R.string.car_music_which_desc))
                        devices.forEach { device ->
                            ChoiceRow(device.name, null, selected = device.address == address, onClick = {
                                settings.chooseCar(device.address, device.name)
                                address = device.address
                            })
                        }
                    }
                }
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
