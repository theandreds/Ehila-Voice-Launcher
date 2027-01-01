package io.github.serifdrms.heyclaude.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.ui.theme.LocalLook

private val RowInset = 12.dp

/**
 * Gives a tappable row rounded corners without cutting into its text: the touch area reaches a
 * little past the content on both sides, while the content stays aligned with its neighbours.
 * Follow it with the click modifier and then [rowPadding].
 */
internal fun Modifier.rowShape(): Modifier = this
    .layout { measurable, constraints ->
        val inset = RowInset.roundToPx()
        val placeable = measurable.measure(constraints.offset(horizontal = inset * 2))
        layout(placeable.width - inset * 2, placeable.height) { placeable.place(-inset, 0) }
    }
    .clip(RoundedCornerShape(18.dp))

internal fun Modifier.rowPadding(): Modifier = padding(horizontal = RowInset, vertical = 8.dp)

/** The large thin title of a page. */
@Composable
internal fun PageTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.displaySmall,
        modifier = Modifier
            .enter(Entrance.RISE)
            .padding(start = 6.dp, top = 8.dp, bottom = 6.dp)
            .semantics { heading() },
    )
}

/** The question or statement at the top of a step, with an explanation below. */
@Composable
internal fun Heading(title: String, text: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Lets a little of the moving light through, but not so much that grey text on the card suffers. */
@Composable
internal fun cardColor(): Color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.87f)

/** A card. Inside an open settings section it is a part of that card instead; see [LocalInSection]. */
@Composable
internal fun Panel(
    modifier: Modifier = Modifier,
    color: Color = cardColor(),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalInSection.current) {
        // Part of an open section: its entries stand on their own, see [Entry].
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EntryGap), content = content)
        return
    }
    Surface(
        color = color,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(28.dp),
        border = litEdge(),
        modifier = modifier
            .enter(Entrance.RISE)
            .fillMaxWidth()
            .lifted(RoundedCornerShape(28.dp)),
    ) {
        Column(
            Modifier
                .sheen()
                .animateContentSize(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

/** Between the entries of an open section. */
internal val EntryGap = 6.dp

private val EntryShape = RoundedCornerShape(20.dp)

/**
 * One option with everything that belongs to it, such as the hours below their switch. In an open
 * settings section it is set into the card, apart from its neighbours; elsewhere it adds nothing.
 * Tappable rows bring some height of their own; [tall] makes up for it where there are none.
 */
@Composable
internal fun Entry(modifier: Modifier = Modifier, tall: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val arrangement = Arrangement.spacedBy(14.dp)
    if (!LocalInSection.current) {
        Column(modifier, verticalArrangement = arrangement, content = content)
        return
    }
    Column(
        verticalArrangement = arrangement,
        modifier = modifier
            .fillMaxWidth()
            .clip(EntryShape)
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.5f))
            .inset(EntryShape)
            .animateContentSize(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow))
            .padding(horizontal = 14.dp, vertical = if (tall) 14.dp else 7.dp),
        content = content,
    )
}

/** What a panel is about, above its entries. In an open section it lines up with their text. */
@Composable
internal fun Explanation(title: String, text: String) {
    val inset = if (LocalInSection.current) Modifier.padding(horizontal = 14.dp, vertical = 8.dp) else Modifier
    Label(title, text, inset)
}

/** Asks before something is skipped, and says where to find it again. */
@Composable
internal fun SkipDialog(@StringRes question: Int, onSkip: () -> Unit, onStay: () -> Unit) {
    AlertDialog(
        onDismissRequest = onStay,
        icon = { Icon(painterResource(R.drawable.ic_compass), contentDescription = null) },
        title = { Text(stringResource(question)) },
        text = {
            Text(
                stringResource(R.string.skip_text, stringResource(R.string.tab_settings), stringResource(R.string.group_help)),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = { TextButton(onClick = onSkip) { Text(stringResource(R.string.guide_skip)) } },
        dismissButton = { TextButton(onClick = onStay) { Text(stringResource(R.string.skip_stay)) } },
    )
}

/** A thin line between parts of a card. */
@Composable
internal fun Hairline() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

/** The pill button. The main one is solid; the others are translucent. */
@Composable
internal fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    main: Boolean = false,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    val look = LocalLook.current
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val content = if (main) look.onAction else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .pressable(source)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .then(if (enabled) Modifier.lifted(CircleShape, 4.dp) else Modifier)
            .clip(CircleShape)
            .background(if (main) look.action else MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(if (main) Modifier else Modifier.sheen())
            .clickable(source, ripple(), enabled = enabled, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            }
            .heightIn(min = if (main) 58.dp else 48.dp)
            .padding(horizontal = 22.dp, vertical = 10.dp),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text,
            color = content,
            style = if (main) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun Label(title: String, description: String?, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null) {
    if (icon != null) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            SettingIcon(icon)
            Spacer(Modifier.width(14.dp))
            Label(title, description, Modifier.weight(1f))
        }
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (description != null) {
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    @DrawableRes icon: Int,
    onChange: (Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .enter(Entrance.SLIDE)
            .fillMaxWidth()
            .rowShape()
            .toggleable(value = checked, role = Role.Switch) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                onChange(it)
            }
            .rowPadding(),
    ) {
        Label(title, description, Modifier.weight(1f), icon)
        Spacer(Modifier.width(14.dp))
        GradientSwitch(checked)
    }
}

@Composable
internal fun ChoiceRow(
    title: String,
    description: String?,
    selected: Boolean,
    onClick: () -> Unit,
    @DrawableRes icon: Int? = null,
    trailing: @Composable () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.enter(Entrance.SLIDE)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .rowShape()
                .selectable(selected = selected, role = Role.RadioButton) {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onClick()
                }
                .rowPadding(),
        ) {
            GradientRadio(selected)
            Spacer(Modifier.width(14.dp))
            Label(title, description, Modifier.weight(1f))
            if (icon != null) {
                Spacer(Modifier.width(12.dp))
                SettingIcon(icon)
            }
        }
        trailing()
    }
}

/** A tappable row that starts with an icon showing what it does. */
@Composable
internal fun ActionRow(
    @DrawableRes icon: Int,
    title: String,
    description: String?,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .enter(Entrance.SLIDE)
            .fillMaxWidth()
            .rowShape()
            .clickable(role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            }
            .rowPadding(),
    ) {
        Label(title, description, Modifier.weight(1f), icon)
        trailing()
    }
}

/** What a setting is about, at a glance. Quieter than [Badge], which marks something as done. */
@Composable
internal fun SettingIcon(@DrawableRes icon: Int) {
    val color = MaterialTheme.colorScheme.primary
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .background(color.copy(alpha = 0.13f), CircleShape),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(21.dp))
    }
}

/** Round accent badge with an icon. */
@Composable
internal fun Badge(@DrawableRes icon: Int, size: Int = 32) {
    val look = LocalLook.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size.dp)
            .lifted(CircleShape, 3.dp, look.accentStart.copy(alpha = 0.45f))
            .background(accentBrush(), CircleShape)
            .gloss(CircleShape),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = look.onAccent,
            modifier = Modifier.size((size * 0.56f).dp),
        )
    }
}

/** A gradient bar from 0 to 1 that glides to each new value. */
@Composable
internal fun MeterBar(value: Float, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val shown = animateFloatAsState(
        value.coerceIn(0f, 1f),
        spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow),
        label = "meter",
    )
    Canvas(
        modifier
            .fillMaxWidth()
            .height(10.dp),
    ) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        val filled = size.width * shown.value.coerceIn(0f, 1f)
        if (filled > 1f) {
            drawRoundRect(
                Brush.horizontalGradient(listOf(look.accentStart, look.accentEnd), endX = size.width),
                size = Size(filled.coerceAtLeast(size.height), size.height),
                cornerRadius = radius,
            )
        }
    }
}
