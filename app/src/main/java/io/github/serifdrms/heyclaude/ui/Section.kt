package io.github.serifdrms.heyclaude.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.ui.theme.LocalLook

/** The parts of the settings page. Each is one line until it is opened. */
internal enum class Section(@DrawableRes val icon: Int, @StringRes val title: Int, @StringRes val summary: Int) {
    OPENING(R.drawable.ic_spark, R.string.group_opening, R.string.summary_opening),
    CAR(R.drawable.ic_car, R.string.car_title, R.string.car_auto_title),
    BEHAVIOUR(R.drawable.ic_tune, R.string.group_behaviour, R.string.summary_behaviour),
    SHADE(R.drawable.ic_bell, R.string.group_shade, R.string.summary_shade),
    LOOK(R.drawable.ic_palette, R.string.group_look, R.string.summary_look),
    LANGUAGE(R.drawable.ic_language, R.string.group_language, R.string.language_auto),
    BACKUP(R.drawable.ic_cloud, R.string.group_backup, R.string.summary_backup),
    SETUP(R.drawable.ic_list, R.string.setup_title, R.string.setup_complete),
    HELP(R.drawable.ic_compass, R.string.group_help, R.string.summary_help),
    SUPPORT(R.drawable.ic_heart, R.string.group_support, R.string.summary_support),
    ABOUT(R.drawable.ic_info, R.string.group_about, R.string.summary_about),
}

/** Where a section stands in its group, which rounds the group's outer corners more than the inner ones. */
internal enum class Standing { FIRST, MIDDLE, LAST }

/** True inside an open section, where a [Panel] is a part of the section and not a card of its own. */
internal val LocalInSection = staticCompositionLocalOf { false }

/** Sections that belong together: a small heading, and close below it the sections as one block. */
@Composable
internal fun SettingsGroup(@StringRes title: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(if (calmStyle) 16.dp else 3.dp)) {
        GroupTitle(title)
        content()
    }
}

/** The small heading above cards that belong together. */
@Composable
internal fun GroupTitle(@StringRes title: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .enter(Entrance.RISE)
            .padding(start = 20.dp, top = 12.dp, bottom = 5.dp)
            .semantics { heading() },
    )
}

/**
 * One card for a heading and everything that belongs to it. Only headings carry the solid accent
 * colour; the options inside have quiet icons and stay within the card, below a tinted head.
 */
@Composable
internal fun SettingsSection(
    section: Section,
    standing: Standing = Standing.MIDDLE,
    summary: String = stringResource(section.summary),
    content: @Composable () -> Unit,
) {
    val finder = LocalOptionFinder.current
    val look = LocalLook.current
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val open = section in finder.open
    // An open section steps out of its block.
    // Raised cards need room for their shadows, so there each stands alone.
    val alone = open || calmStyle
    val top by animateDpAsState(if (alone || standing == Standing.FIRST) 28.dp else 8.dp, tween(260), label = "top")
    val bottom by animateDpAsState(if (alone || standing == Standing.LAST) 28.dp else 8.dp, tween(260), label = "bottom")
    val gap by animateDpAsState(if (open) 7.dp else 0.dp, tween(260), label = "gap")
    val tint = animateFloatAsState(if (open) 1f else 0f, tween(260), label = "tint")

    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)

    Surface(
        color = scheme.surfaceContainer.copy(alpha = if (open) 0.92f else 0.8f),
        contentColor = scheme.onSurface,
        shape = shape,
        border = BorderStroke(1.dp, if (open) look.accentStart.copy(alpha = 0.45f) else look.hairline),
        modifier = Modifier
            .enter(Entrance.RISE)
            .padding(vertical = gap)
            .fillMaxWidth()
            .raised(shape),
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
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
                    .clickable(role = Role.Button) {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        if (open) finder.open.remove(section) else finder.open.add(section)
                    }
                    .padding(horizontal = 20.dp, vertical = 13.dp),
            ) {
                Badge(section.icon, size = 42)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(section.title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (!open) {
                        Text(summary, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Chevron(open)
            }
            AnimatedVisibility(
                visible = open,
                enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(260)),
                exit = shrinkVertically(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(160)),
            ) {
                CompositionLocalProvider(LocalInSection provides true) {
                    Column { content() }
                }
            }
        }
    }
}

/** Points down while closed and turns up when open. */
@Composable
internal fun Chevron(open: Boolean) {
    val turn = animateFloatAsState(if (open) 180f else 0f, spring(dampingRatio = 0.7f), label = "chevron")
    Icon(
        painterResource(R.drawable.ic_expand),
        contentDescription = stringResource(if (open) R.string.collapse else R.string.expand),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.graphicsLayer { rotationZ = turn.value },
    )
}
