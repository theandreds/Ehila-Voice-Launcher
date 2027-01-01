package io.github.serifdrms.heyclaude.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.ui.theme.LocalLook

// The area the lettering covers, pen width included, in the units of its path.
private const val LEFT = -4.3f
private const val TOP = 27f
private const val WIDTH = 202.8f
private const val HEIGHT = 77.5f

private const val PEN = 8.5f
private const val HEIGHT_DP = 27f

/**
 * Round letters drawn with one even pen. The tilted e is also the head of the microphone in the app's
 * icon and on its large button. Drawn for this app, not taken from a font.
 */
private val Letters: Path by lazy {
    PathParser().parsePathString(
        "M1.2,86.8 L38.8,73.2 A20,20 0 1 0 35.3,92.9 " + // e
            "M58,32 V100 M58,80 A18,18 0 0 1 94,80 V100 " + // h
            "M113,61 V100 " + // i
            "M132,32 V88 A12,12 0 0 0 144,100 " + // l
            "M154,80 A20,20 0 1 1 194,80 A20,20 0 1 1 154,80 M194,61 V100", // a
    ).toPath()
}

/** The app's name as a logo, [scale] times as large as on the home page. The dot and the accent take the theme's colour. */
@Composable
internal fun Wordmark(modifier: Modifier = Modifier, scale: Float = 1f) {
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onBackground
    // Any colour can be chosen, and a dark one would be lost on the dark page.
    val accent = if (scheme.background.luminance() < 0.5f) LocalLook.current.accentEnd.within(0.45f, 1f) else scheme.primary
    val name = stringResource(R.string.app_name)
    val height = HEIGHT_DP * scale
    Canvas(
        modifier
            .semantics {
                contentDescription = name
                role = Role.Image
            }
            .size((height * WIDTH / HEIGHT).dp, height.dp),
    ) {
        val unit = size.height / HEIGHT
        withTransform({
            scale(unit, unit, Offset.Zero)
            translate(-LEFT, -TOP)
        }) {
            drawPath(Letters, ink, style = Stroke(PEN, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(accent, PEN * 0.66f, Offset(113f, 42f))
            drawLine(accent, Offset(162f, 32f), Offset(177f, 43f), PEN, StrokeCap.Round)
        }
    }
}
