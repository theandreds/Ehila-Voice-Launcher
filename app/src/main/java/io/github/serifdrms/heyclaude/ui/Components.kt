package io.github.serifdrms.heyclaude.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.ui.theme.LocalLook

/**
 * Gives a tappable row rounded corners without cutting into its text: the touch area reaches a
 * little past the content on all sides, while the content stays aligned with its neighbours and
 * as far from them as anything else.
 * Follow it with the click modifier and then [rowPadding].
 */
internal fun Modifier.rowShape(): Modifier = this
    .outset(horizontal = Space.medium, top = TouchReach, bottom = TouchReach)
    .clip(RoundedCornerShape(18.dp))

internal fun Modifier.rowPadding(): Modifier = padding(horizontal = Space.medium, vertical = TouchReach)

/** The large thin title of a page. */
@Composable
internal fun PageTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.displaySmall,
        modifier = Modifier
            .enter(Entrance.RISE)
            .padding(start = Space.small)
            .semantics { heading() },
    )
}

/** The question or statement at the top of a step, with an explanation below. Lines up with [PageTitle]. */
@Composable
internal fun Heading(title: String, text: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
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
        // Part of an open section: lines set its entries apart, see [Entry].
        Column(modifier.fillMaxWidth(), content = content)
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
                .animateContentSize(settle())
                .padding(Space.card),
            verticalArrangement = Arrangement.spacedBy(Space.large),
            content = content,
        )
    }
}

/**
 * One option with everything that belongs to it, such as the hours below their switch. In an open
 * settings section a line above sets it apart; elsewhere it adds nothing.
 */
@Composable
internal fun Entry(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val arrangement = Arrangement.spacedBy(Space.large)
    if (!LocalInSection.current) {
        Column(modifier, verticalArrangement = arrangement, content = content)
        return
    }
    Column(modifier.fillMaxWidth()) {
        // Stronger than a usual hairline, which is hard to see on the dark ground of a section.
        HorizontalDivider(
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
            modifier = Modifier.padding(horizontal = Space.medium),
        )
        Column(
            verticalArrangement = arrangement,
            modifier = Modifier
                .animateContentSize(settle())
                .padding(horizontal = Space.medium, vertical = Space.large),
            content = content,
        )
    }
}

/** What a panel is about, above its entries. In an open section it lines up with their text. */
@Composable
internal fun Explanation(title: String, text: String) {
    val inset = if (LocalInSection.current) Modifier.padding(horizontal = Space.medium, vertical = Space.large) else Modifier
    Label(title, text, Modifier.enter(Entrance.SLIDE).then(inset))
}

/** Asks before something is skipped, and says where to find it again. */
@Composable
internal fun SkipDialog(@StringRes question: Int, onSkip: () -> Unit, onStay: () -> Unit) {
    ConfirmDialog(
        icon = R.drawable.ic_compass,
        question = stringResource(question),
        text = stringResource(R.string.skip_text, stringResource(R.string.tab_settings), stringResource(R.string.group_help)),
        confirm = stringResource(R.string.guide_skip),
        dismiss = stringResource(R.string.skip_stay),
        onConfirm = onSkip,
        onDismiss = onStay,
    )
}

/** Asks before something that can't be taken back, or that leads out of the app. */
@Composable
internal fun ConfirmDialog(
    @DrawableRes icon: Int,
    question: String,
    text: String,
    confirm: String,
    dismiss: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(icon), contentDescription = null) },
        title = { Text(question) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss) } },
    )
}

/** A thin line between parts of a card. */
@Composable
internal fun Hairline() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

/**
 * A text field with its [label] above it, so that nothing interrupts its border. Put the modifier
 * given to [field] on it: it lets the screen reader say the label there instead of by itself.
 * [indent] lines the label up with text that stands directly on the page.
 */
@Composable
internal fun LabelledField(
    label: String, modifier: Modifier = Modifier, indent: Dp = 0.dp, field: @Composable (Modifier) -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.small)) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .padding(horizontal = indent)
                .clearAndSetSemantics { },
        )
        field(
            Modifier
                .fillMaxWidth()
                .semantics { contentDescription = label },
        )
    }
}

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
    val strength = animateFloatAsState(if (enabled) 1f else 0.4f, tween(Pace.CHANGE), label = "enabled")
    val content = if (main) look.onAction else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .pressable(source)
            .graphicsLayer { alpha = strength.value }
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
            Spacer(Modifier.width(Space.small))
        }
        Swap(text, alignment = Alignment.Center) {
            Text(
                it,
                color = content,
                style = if (main) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun Label(title: String, description: String?, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null) {
    if (icon != null) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            SettingIcon(icon)
            Spacer(Modifier.width(Space.medium))
            Label(title, description, Modifier.weight(1f))
        }
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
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

/**
 * Whether the text is so large for the width of the screen that a button beside it would leave it
 * no room, and break its words.
 */
@Composable
internal fun textIsLarge(): Boolean {
    val density = LocalDensity.current
    val width = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    return width / density.fontScale < 290.dp
}

/** A [label] with what can be done about it beside it or, with large text, across the card below. */
@Composable
internal fun LabelAndAction(
    label: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    below: Boolean = textIsLarge(),
    action: @Composable (Modifier) -> Unit,
) {
    if (below) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.medium)) {
            label(Modifier.fillMaxWidth())
            action(Modifier.fillMaxWidth())
        }
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            label(Modifier.weight(1f))
            Spacer(Modifier.width(Space.medium))
            action(Modifier)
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
        Spacer(Modifier.width(Space.medium))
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
            Spacer(Modifier.width(Space.medium))
            Label(title, description, Modifier.weight(1f))
            if (icon != null) {
                Spacer(Modifier.width(Space.medium))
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

internal val SettingIconSize = 40.dp

/** What a setting is about, at a glance. Quieter than [Badge], which marks something as done. */
@Composable
internal fun SettingIcon(@DrawableRes icon: Int) {
    val color = MaterialTheme.colorScheme.primary
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(SettingIconSize)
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

/** A [MeterBar] with what it shows written above. Only this is rebuilt when [value] changes. */
@Composable
internal fun Meter(@StringRes caption: Int, value: () -> Float) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
        Text(stringResource(caption), style = MaterialTheme.typography.labelMedium)
        MeterBar(value())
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
