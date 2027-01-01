package io.github.serifdrms.heyclaude.ui

import android.Manifest
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.openAppPage
import io.github.serifdrms.heyclaude.openNotificationPage

/**
 * Returns what a button calls to ask for [permission]. After two refusals Android answers no by
 * itself and shows nothing, so the button would seem dead. Then a dialog says what to switch on
 * and leads to the app's page in the phone's settings.
 */
@Composable
internal fun rememberPermission(permission: String, onAnswer: (granted: Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var blocked by remember { mutableStateOf(false) }
    var explainedBefore by remember { mutableStateOf(false) }

    // True after the first refusal, and false again once Android has stopped asking.
    fun mayExplain() = activity?.shouldShowRequestPermissionRationale(permission) == true

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // If it was true before, this was the second refusal: the user has just seen the question.
        blocked = !granted && !explainedBefore && !mayExplain()
        onAnswer(granted)
    }
    if (blocked) {
        val microphone = permission == Manifest.permission.RECORD_AUDIO
        ConfirmDialog(
            icon = if (microphone) R.drawable.ic_mic else R.drawable.ic_bell,
            question = stringResource(R.string.blocked_title),
            text = stringResource(if (microphone) R.string.blocked_mic else R.string.blocked_notifications),
            confirm = stringResource(R.string.open_settings),
            dismiss = stringResource(R.string.cancel),
            onConfirm = {
                blocked = false
                if (microphone) context.openAppPage() else context.openNotificationPage()
            },
            onDismiss = { blocked = false },
        )
    }
    return {
        explainedBefore = mayExplain()
        launcher.launch(permission)
    }
}
