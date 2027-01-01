package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.ui.theme.LocalLook

/** The one switch on the home page. All of it reacts to a tap, because it is used in the car. */
@Composable
internal fun CarCard(on: Boolean, description: String, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val look = LocalLook.current
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val tint = animateFloatAsState(if (on) 1f else 0f, tween(260), label = "car tint")
    val glow = animateFloatAsState(
        if (on) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "car light",
    )
    Surface(
        color = cardColor(),
        contentColor = scheme.onSurface,
        shape = RoundedCornerShape(28.dp),
        border = if (on) BorderStroke(1.dp, look.accentStart.copy(alpha = 0.45f)) else litEdge(),
        modifier = modifier
            .enter(Entrance.RISE)
            .fillMaxWidth()
            .lifted(RoundedCornerShape(28.dp)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .sheen()
                .drawBehind {
                    drawRect(
                        Brush.horizontalGradient(
                            listOf(
                                look.accentStart.copy(alpha = 0.26f * tint.value),
                                look.accentEnd.copy(alpha = 0.14f * tint.value),
                            ),
                        ),
                    )
                }
                .toggleable(value = on, role = Role.Switch) {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onChange(it)
                }
                .padding(Space.card),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp)) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(scheme.primary.copy(alpha = 0.13f), CircleShape),
                )
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            alpha = glow.value.coerceIn(0f, 1f)
                            scaleX = 0.7f + 0.3f * glow.value
                            scaleY = scaleX
                        }
                        .lifted(CircleShape, 4.dp, look.accentStart.copy(alpha = 0.5f))
                        .background(accentBrush(), CircleShape)
                        .gloss(CircleShape),
                )
                Icon(
                    painterResource(R.drawable.ic_car),
                    contentDescription = null,
                    tint = if (on) look.onAccent else scheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.width(Space.medium))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
                Text(stringResource(R.string.car_title), style = MaterialTheme.typography.titleLarge)
                Text(description, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(Space.medium))
            GradientSwitch(on)
        }
    }
}
