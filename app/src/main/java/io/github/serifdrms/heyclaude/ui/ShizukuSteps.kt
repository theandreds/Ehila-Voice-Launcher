package io.github.serifdrms.heyclaude.ui

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.open
import io.github.serifdrms.heyclaude.openStore
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge

/** What to do, and the place the button opens for it. */
private enum class ShizukuStep(@StringRes val text: Int, @StringRes val button: Int, val go: (Context) -> Unit) {
    INSTALL(R.string.shizuku_step_install, R.string.open_store, { it.openStore(ShizukuBridge.MANAGER_PACKAGE) }),
    DEVELOPER(R.string.shizuku_step_developer, R.string.open_settings, { it.open(Settings.ACTION_DEVICE_INFO_SETTINGS) }),
    WIRELESS(R.string.shizuku_step_wireless, R.string.open_settings, { it.open(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }),
    PAIRING(R.string.shizuku_step_pairing, R.string.shizuku_open_app, { ShizukuBridge.openManager(it) }),
    CODE(R.string.shizuku_step_code, R.string.open_settings, { it.open(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }),
    START(R.string.shizuku_step_start, R.string.shizuku_open_app, { ShizukuBridge.openManager(it) }),
}

/** Wireless debugging, which Shizuku is started with on the phone itself, came with Android 11. */
internal val shizukuStepsAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

/** Getting Shizuku to run for the first time, one step after the other. */
@Composable
internal fun ShizukuSteps(installed: Boolean) {
    val context = LocalContext.current
    var reached by rememberSaveable { mutableStateOf(ShizukuStep.INSTALL) }
    // Installing it is what the first step is about, so that one is over as soon as it is there.
    val first = if (installed) ShizukuStep.DEVELOPER else ShizukuStep.INSTALL
    val step = maxOf(reached, first)
    fun move(by: Int) {
        reached = ShizukuStep.entries[step.ordinal + by]
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.medium)) {
        Swap(step) { shown ->
            Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
                Text(
                    stringResource(R.string.train_step, shown.ordinal + 1, ShizukuStep.entries.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(stringResource(shown.text), style = MaterialTheme.typography.bodyLarge)
            }
        }
        PillButton(stringResource(step.button), { step.go(context) }, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            PillButton(stringResource(R.string.back), { move(-1) }, Modifier.weight(1f), enabled = step > first)
            PillButton(stringResource(R.string.next), { move(1) }, Modifier.weight(1f), enabled = step < ShizukuStep.entries.last())
        }
    }
}
