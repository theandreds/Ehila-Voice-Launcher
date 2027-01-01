package io.github.serifdrms.heyclaude.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R

/*
 * Share, support and feedback: plain names with a small icon at the end of the settings. Neither
 * they nor what opens below them lies on a card, so that they don't pass for settings.
 */

private val LinkIcon = 18.dp

/** Stronger than a hairline on a card, because the background behind it moves. */
@Composable
private fun lineColor(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)

/** The names side by side. What belongs to them unfolds below, one at a time. */
@Composable
internal fun Shortcuts(sections: List<Section>, content: @Composable (Section) -> Unit) {
    val finder = LocalOptionFinder.current
    Column(Modifier.enter(Entrance.RISE).centredOnOpening(sections.firstOrNull { it in finder.open })) {
        BoxWithConstraints {
            val stacked = !fitsInOneLine(sections.map { stringResource(it.title) }, constraints.maxWidth)
            // Each as wide as its name, because the names differ a lot in some languages.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth(),
            ) {
                sections.forEachIndexed { index, section ->
                    if (index > 0) VerticalDivider(Modifier.height(LinkIcon), color = lineColor())
                    ShortcutLink(section, open = section in finder.open, stacked) { finder.toggle(section) }
                }
            }
        }
        sections.forEach { section ->
            AnimatedVisibility(section in finder.open, enter = unfold, exit = fold) {
                Column {
                    HorizontalDivider(color = lineColor())
                    content(section)
                }
            }
        }
    }
}

/** Whether there is room for icons beside the names. With enlarged text they go above them instead. */
@Composable
private fun fitsInOneLine(names: List<String>, width: Int): Boolean {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleSmall
    val around = with(LocalDensity.current) { (LinkIcon + Space.tiny * 3 + Space.small).roundToPx() }
    return names.sumOf { measurer.measure(it, style, maxLines = 1).size.width + around } <= width
}

/** Open, its name takes on the accent colour and a mark on the line below leads to what belongs to it. */
@Composable
private fun ShortcutLink(section: Section, open: Boolean, stacked: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val name by animateColorAsState(if (open) scheme.primary else scheme.onSurface, tween(Pace.CHANGE), label = "name")
    val mark = animateFloatAsState(if (open) 1f else 0f, tween(Pace.CHANGE), label = "mark")
    val accent = scheme.primary
    val modifier = Modifier
        .drawBehind {
            val wide = size.width * mark.value
            val high = 2.dp.toPx()
            drawRect(accent, Offset((size.width - wide) / 2, size.height - high), Size(wide, high), alpha = mark.value)
        }
        .clickable(onClickLabel = stringResource(if (open) R.string.collapse else R.string.expand), role = Role.Button) {
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        }
        .heightIn(min = 48.dp)
        .padding(horizontal = Space.tiny)
    val icon = @Composable { LinkIcon(section.icon) }
    val text = @Composable {
        Text(
            stringResource(section.title),
            style = MaterialTheme.typography.titleSmall,
            color = name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (stacked) {
        Column(
            modifier.padding(vertical = Space.small),
            verticalArrangement = Arrangement.spacedBy(Space.tiny),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            icon()
            text()
        }
    } else {
        Row(
            modifier,
            horizontalArrangement = Arrangement.spacedBy(Space.tiny),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            text()
        }
    }
}

@Composable
private fun LinkIcon(@DrawableRes icon: Int) {
    Icon(
        painterResource(icon),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(LinkIcon),
    )
}

/** One of the things below an open name, written like the name itself. A line sets it apart from the one before. */
@Composable
internal fun LinkRow(
    @DrawableRes icon: Int,
    title: String,
    description: String,
    onClick: () -> Unit,
    first: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    Column(Modifier.enter(Entrance.SLIDE)) {
        if (!first) HorizontalDivider(color = lineColor())
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.medium),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onClick()
                }
                .padding(horizontal = Space.small, vertical = Space.medium),
        ) {
            LinkIcon(icon)
            LinkText(title, description, Modifier.weight(1f))
            trailing()
        }
    }
}

/** Something to know about the things below an open name. */
@Composable
internal fun LinkNote(title: String, text: String, first: Boolean = false) {
    Column(Modifier.enter(Entrance.SLIDE)) {
        if (!first) HorizontalDivider(color = lineColor())
        LinkText(title, text, Modifier.padding(horizontal = Space.small, vertical = Space.medium))
    }
}

@Composable
private fun LinkText(title: String, text: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        // Not the usual grey, which needs the calm ground of a card.
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
        )
    }
}
