// Modified by andreds; see CHANGELOG.md.
package io.github.serifdrms.heyclaude

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.serifdrms.heyclaude.service.AutoStart
import io.github.serifdrms.heyclaude.service.ListenerService
import io.github.serifdrms.heyclaude.ui.HeyClaudeScreens
import io.github.serifdrms.heyclaude.ui.theme.HeyClaudeTheme

class MainActivity : ComponentActivity() {

    private var resumeListening = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        resumeListening = savedInstanceState == null
        enableEdgeToEdge()
        // Only when opened from the home screen: the tile and the reminder should get to the point.
        val intro = savedInstanceState == null && intent.action == Intent.ACTION_MAIN &&
            !intent.getBooleanExtra(EXTRA_RESUME, false)
        window.isNavigationBarContrastEnforced = false
        setContent {
            HeyClaudeTheme {
                HeyClaudeScreens(intro)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_RESUME, false)) resumeListening = true
    }

    override fun onResume() {
        super.onResume()
        // If listening was on before a reboot or update, opening the app is enough to restore it.
        if (resumeListening && AutoStart.isWanted(this)) ListenerService.start(this)
        resumeListening = false
    }

    companion object {
        private const val EXTRA_RESUME = "resume"

        /** Opens the app and starts listening again, if that was on before. */
        fun resumeIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java).putExtra(EXTRA_RESUME, true)
    }
}
