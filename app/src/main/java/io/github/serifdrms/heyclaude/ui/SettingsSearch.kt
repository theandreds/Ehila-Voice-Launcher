package io.github.serifdrms.heyclaude.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.ui.theme.LocalLook

private const val MAX_RESULTS = 5

/** Search over all options, with suggestions and with the best match completed while typing. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsSearch(onOpen: (Option) -> Unit) {
    val context = LocalContext.current
    val language = LocalConfiguration.current.locales[0]
    val scheme = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val entries = remember(context, language) {
        Option.entries.filter { it.available }
            .map { SearchEntry(it, context.getString(it.title), context.getString(it.words)) }
    }
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var focused by remember { mutableStateOf(false) }

    val query = field.text
    val results = remember(query, entries) { search(query, entries).take(MAX_RESULTS) }
    // Nothing typed yet: the first few options are a reasonable guess.
    val shown = if (query.isBlank()) entries.take(4) else results
    val ghost = if (focused) results.firstOrNull()?.let { completion(query, it.title) } else null

    fun close() {
        field = TextFieldValue()
        focus.clearFocus()
    }

    fun open(option: Option) {
        close()
        onOpen(option)
    }

    BackHandler(enabled = focused || query.isNotEmpty()) { close() }

    // With the keyboard up, Android uses the back gesture to hide it and never tells the app.
    // So the keyboard going away is what closes the search.
    val keyboard = WindowInsets.isImeVisible
    var keyboardSeen by remember { mutableStateOf(false) }
    LaunchedEffect(keyboard, focused) {
        if (focused && keyboard) {
            keyboardSeen = true
        } else if (keyboardSeen) {
            keyboardSeen = false
            if (focused) close()
        }
    }

    Column(Modifier.enter(Entrance.RISE)) {
        val label = stringResource(R.string.search_hint)
        val style = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface)
        val edge by animateColorAsState(
            if (focused) scheme.primary else LocalLook.current.hairline, tween(Pace.CHANGE), label = "search edge",
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .mark(LocalTourMarks.current, TourStop.SEARCH)
                .fillMaxWidth()
                .height(56.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainer.copy(alpha = 0.9f))
                .inset(CircleShape)
                .border(1.dp, edge, CircleShape)
                .padding(start = Space.card, end = Space.tiny),
        ) {
            Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = scheme.onSurfaceVariant)
            Spacer(Modifier.width(Space.medium))
            BasicTextField(
                value = field,
                onValueChange = { field = it },
                textStyle = style,
                singleLine = true,
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { results.firstOrNull()?.let { open(it.target) } }),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = label },
                decorationBox = { input ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(label, style = style, color = scheme.onSurfaceVariant, maxLines = 1)
                        } else if (ghost != null) {
                            // The typed part is invisible here; it only pushes the rest into place.
                            Text(
                                buildAnnotatedString {
                                    withStyle(SpanStyle(color = scheme.onSurface.copy(alpha = 0f))) { append(query) }
                                    append(ghost)
                                },
                                style = style,
                                color = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                            )
                        }
                        input()
                    }
                },
            )
            if (ghost != null) {
                IconButton(
                    onClick = {
                        results.firstOrNull()?.let { field = TextFieldValue(it.title, TextRange(it.title.length)) }
                    },
                ) {
                    Icon(
                        painterResource(R.drawable.ic_complete),
                        contentDescription = stringResource(R.string.search_complete),
                        tint = scheme.primary,
                    )
                }
            }
            // Always in the same place at the end, so clearing takes one tap at any time.
            AnimatedVisibility(
                query.isNotEmpty(),
                enter = fadeIn(tween(Pace.CHANGE)) + scaleIn(settle(), 0.5f),
                exit = fadeOut(tween(Pace.LEAVE)) + scaleOut(tween(Pace.LEAVE), 0.5f),
            ) {
                IconButton(onClick = { field = TextFieldValue() }) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.search_clear),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = focused || query.isNotEmpty(),
            enter = unfold,
            exit = fold,
        ) {
            Panel(Modifier.padding(top = Space.small)) {
                if (query.isBlank()) {
                    Text(
                        stringResource(R.string.search_suggestions),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                } else if (shown.isEmpty()) {
                    Label(stringResource(R.string.search_nothing), stringResource(R.string.search_nothing_desc))
                }
                Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
                    shown.forEach { entry ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .rowShape()
                                .clickable { open(entry.target) }
                                .rowPadding(),
                        ) {
                            Label(entry.title, stringResource(entry.target.place), Modifier.weight(1f), entry.target.icon)
                            Icon(
                                painterResource(R.drawable.ic_complete),
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
