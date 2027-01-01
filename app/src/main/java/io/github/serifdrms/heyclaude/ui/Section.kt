package io.github.serifdrms.heyclaude.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.serifdrms.heyclaude.R

/**
 * The parts of the settings page, with an icon drawn in thin lines. Each is one line until it is
 * opened; a [shortcut] is a name below the groups instead.
 */
internal enum class Section(@DrawableRes val icon: Int, @StringRes val title: Int, val shortcut: Boolean = false) {
    OPENING(R.drawable.ic_line_voice, R.string.group_opening),
    CAR(R.drawable.ic_line_wheel, R.string.car_title),
    BEHAVIOUR(R.drawable.ic_line_switch, R.string.group_behaviour),
    SHADE(R.drawable.ic_line_bell, R.string.group_shade),
    LOOK(R.drawable.ic_line_palette, R.string.group_look),
    LANGUAGE(R.drawable.ic_line_letters, R.string.group_language),
    BACKUP(R.drawable.ic_line_save, R.string.group_backup),
    SETUP(R.drawable.ic_line_book, R.string.setup_title),
    HELP(R.drawable.ic_line_question, R.string.group_help),
    ABOUT(R.drawable.ic_line_info, R.string.group_about),
    SHARE(R.drawable.ic_line_share, R.string.group_share, shortcut = true),
    SUPPORT(R.drawable.ic_line_cup, R.string.group_support, shortcut = true),
    FEEDBACK(R.drawable.ic_line_chat, R.string.group_feedback, shortcut = true),
}

private val GroupShape = RoundedCornerShape(28.dp)

/** A part set into a card. */
internal val WellShape = RoundedCornerShape(20.dp)

private val IconSize = 24.dp

private val unfold = expandVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(260))
private val fold = shrinkVertically(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(160))

/** True inside an open section, where a [Panel] is a part of the section and not a card of its own. */
internal val LocalInSection = staticCompositionLocalOf { false }

/** Cards that belong together, below a small heading. */
@Composable
internal fun Group(@StringRes title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column {
        GroupTitle(title)
        Column(verticalArrangement = Arrangement.spacedBy(Space.large), content = content)
    }
}

/** Sections that belong together: one card with a line for each. */
@Composable
internal fun SettingsGroup(@StringRes title: Int, content: @Composable () -> Unit) {
    Group(title) { SettingsCard { content() } }
}

@Composable
private fun SettingsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = cardColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = GroupShape,
        border = litEdge(),
        modifier = modifier
            .enter(Entrance.RISE)
            .fillMaxWidth()
            .lifted(GroupShape),
    ) {
        Column(Modifier.sheen(), content = content)
    }
}

/** Lines up with the text in the cards, and is closer to them than to what comes before. */
@Composable
private fun GroupTitle(@StringRes title: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .enter(Entrance.RISE)
            .padding(start = Space.card, top = Space.small, bottom = Space.small)
            .semantics { heading() },
    )
}

/**
 * A line in the card of its group. Open, it takes on the accent colour, and what belongs to it
 * lies below in a part set into the card.
 */
@Composable
internal fun SettingsSection(section: Section, first: Boolean = false, content: @Composable () -> Unit) {
    val finder = LocalOptionFinder.current
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val open = section in finder.open
    val name by animateColorAsState(if (open) scheme.primary else scheme.onSurface, tween(260), label = "name")

    Column(Modifier.centredOnOpening(section.takeIf { open })) {
        // Starts below the names, so the icons form a column of their own.
        if (!first) Box(Modifier.padding(start = Space.card + IconSize + Space.medium, end = Space.card)) { Hairline() }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    finder.toggle(section)
                }
                .heightIn(min = 48.dp)
                .padding(horizontal = Space.card, vertical = Space.medium),
        ) {
            Icon(
                painterResource(section.icon),
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(IconSize),
            )
            Spacer(Modifier.width(Space.medium))
            Text(
                stringResource(section.title),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp, lineHeight = 24.sp),
                color = name,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            Spacer(Modifier.width(Space.medium))
            Chevron(open)
        }
        Unfolded(open, content)
    }
}

/** The part set into the card, below the line or button that opens it. */
@Composable
private fun Unfolded(open: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = open,
        enter = unfold,
        exit = fold,
    ) {
        CompositionLocalProvider(LocalInSection provides true) {
            Column(
                Modifier
                    .padding(start = Space.small, end = Space.small, bottom = Space.small)
                    .clip(WellShape)
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.5f))
                    .inset(WellShape)
                    // Pushes the line above the first entry out of sight.
                    .offset(y = (-1).dp),
            ) { content() }
        }
    }
}

/**
 * Sections within reach without opening a group: names with a small icon, side by side on the bare
 * page, so that they don't pass for settings. What belongs to them unfolds in a card below, one at
 * a time.
 */
@Composable
internal fun Shortcuts(sections: List<Section>, content: @Composable (Section) -> Unit) {
    val finder = LocalOptionFinder.current
    Column(Modifier.enter(Entrance.RISE).centredOnOpening(sections.firstOrNull { it in finder.open })) {
        // Each as wide as its name, because the names differ a lot in some languages.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth(),
        ) {
            sections.forEachIndexed { index, section ->
                if (index > 0) VerticalDivider(Modifier.height(18.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))
                ShortcutLink(section, open = section in finder.open) { finder.toggle(section) }
            }
        }
        sections.forEach { section ->
            AnimatedVisibility(section in finder.open, enter = unfold, exit = fold) {
                CompositionLocalProvider(LocalInSection provides true) {
                    Box(Modifier.padding(top = Space.small)) {
                        SettingsCard {
                            // Pushes the line above the first entry out of sight.
                            Box(Modifier.offset(y = (-1).dp)) { content(section) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutLink(section: Section, open: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val name by animateColorAsState(if (open) scheme.primary else scheme.onSurface, tween(260), label = "name")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.tiny),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClickLabel = stringResource(if (open) R.string.collapse else R.string.expand), role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = Space.tiny),
    ) {
        Icon(
            painterResource(section.icon),
            contentDescription = null,
            tint = scheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            stringResource(section.title),
            style = MaterialTheme.typography.titleSmall,
            color = name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
