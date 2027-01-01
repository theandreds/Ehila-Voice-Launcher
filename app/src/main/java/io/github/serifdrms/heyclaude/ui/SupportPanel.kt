package io.github.serifdrms.heyclaude.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.open

/**
 * Where friends get the app, where donations go and where feedback is collected. The links are whole
 * addresses, the others are user names from paypal.me and revolut.me. What is empty isn't shown.
 */
internal object Support {
    private const val INSTALL_LINK = "https://github.com/theandreds/Ehila-Voice-Launcher"
    private const val ISSUES_LINK = "https://github.com/theandreds/Ehila-Voice-Launcher/issues"
    private const val PAYPAL_USER = "andrearossi0014"
    private const val REVOLUT_USER = "rossiandrea00"

    val install: String? = INSTALL_LINK.takeIf { it.isNotBlank() }
    val issues: String? = ISSUES_LINK.takeIf { it.isNotBlank() }
    val donations: List<Pair<String, String>> = listOfNotNull(
        PAYPAL_USER.takeIf { it.isNotBlank() }?.let { "PayPal" to "https://paypal.me/$it" },
        REVOLUT_USER.takeIf { it.isNotBlank() }?.let { "Revolut" to "https://revolut.me/$it" },
    )
}

/** Passing the app on, by link or QR code. */
@Composable
internal fun SharePanel() {
    val context = LocalContext.current
    val link = Support.install ?: return
    val message = stringResource(R.string.share_message, link)
    Panel {
        Entry {
            ActionRow(
                R.drawable.ic_share,
                stringResource(R.string.share_send),
                stringResource(R.string.share_send_desc),
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
                    context.startActivity(Intent.createChooser(send, null))
                },
            )
        }
        Entry { QrRow(link) }
    }
}

/** Donations. */
@Composable
internal fun SupportPanel() {
    val context = LocalContext.current
    Panel {
        Explanation(stringResource(R.string.support_title), stringResource(R.string.support_desc))
        Support.donations.forEach { (name, address) ->
            Entry {
                ActionRow(
                    R.drawable.ic_heart,
                    stringResource(R.string.donate_with, name),
                    stringResource(R.string.donate_desc),
                    onClick = { context.openPage(address) },
                )
            }
        }
    }
}

/** Opens the forms of the public repository. The app adds nothing to them, no log and no details of the phone. */
@Composable
internal fun FeedbackPanel() {
    val context = LocalContext.current
    val issues = Support.issues ?: return
    Panel {
        Entry {
            ActionRow(
                R.drawable.ic_flask,
                stringResource(R.string.feedback_problem),
                stringResource(R.string.feedback_problem_desc),
                onClick = { context.openPage("$issues/new?template=bug_report.yml") },
            )
        }
        Entry {
            ActionRow(
                R.drawable.ic_spark,
                stringResource(R.string.feedback_idea),
                stringResource(R.string.feedback_idea_desc),
                onClick = { context.openPage("$issues/new?template=idea.yml") },
            )
        }
        Entry(tall = true) { Label(stringResource(R.string.feedback_public), stringResource(R.string.feedback_public_desc)) }
    }
}

/** In the browser, since the app itself stays offline. Without one, the address is shown. */
private fun Context.openPage(address: String) {
    if (!open(Intent.ACTION_VIEW, address)) Toast.makeText(this, address, Toast.LENGTH_LONG).show()
}

@Composable
private fun QrRow(link: String) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.centredOnOpening(link.takeIf { open })) {
        ActionRow(
            R.drawable.ic_qr,
            stringResource(R.string.share_qr),
            stringResource(R.string.share_qr_desc),
            onClick = { open = !open },
        ) {
            Chevron(open)
        }
        AnimatedVisibility(open) {
            Box(Modifier.fillMaxWidth().padding(top = 14.dp), contentAlignment = Alignment.Center) { QrCode(link) }
        }
    }
}

/** Always dark on white with a wide margin, whatever the theme: that is what cameras read best. */
@Composable
private fun QrCode(link: String) {
    val code = remember(link) { qrCode(link) }
    val description = stringResource(R.string.share_qr)
    Canvas(
        Modifier
            .widthIn(max = 260.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(Color.White, RoundedCornerShape(24.dp))
            .padding(26.dp)
            .semantics { contentDescription = description },
    ) {
        val cell = size.width / code.width
        for (y in 0 until code.height) {
            var x = 0
            while (x < code.width) {
                if (!code.get(x, y)) {
                    x++
                    continue
                }
                // Neighbours are drawn as one bar, so no hairlines show between them.
                val start = x
                while (x < code.width && code.get(x, y)) x++
                drawRect(QrInk, Offset(start * cell, y * cell), Size((x - start) * cell, cell + 0.5f))
            }
        }
    }
}

private val QrInk = Color(0xFF1A1512)

private fun qrCode(text: String): BitMatrix = QRCodeWriter().encode(
    text, BarcodeFormat.QR_CODE, 0, 0,
    mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
)
