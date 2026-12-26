/*
 * InlySearchField.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: поле поиска по чату — лупа, текст, крестик «Очистить»; фокус берёт при появлении.
 * Зачем: поиск по сообщениям чата (Ф9c iOS): поле над лентой, найденное касанием показывается в чате.
 * Связи: InlyIconImage, InlyIconButton; рисует экран чата. Аналог на iOS — InlySearchField.swift.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.layout.inlyContrastBorder
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Поле поиска. [prompt] — подсказка; [clearLabel] — подпись крестика; [focusOnAppear] — взять фокус при появлении. */
@Composable
public fun InlySearchField(
    text: String,
    onTextChange: (String) -> Unit,
    prompt: String,
    clearLabel: String,
    modifier: Modifier = Modifier,
    focusOnAppear: Boolean = false,
) {
    // Палитра темы и запрос фокуса.
    val colors = InlyTheme.colors
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusOnAppear) { if (focusOnAppear) focus.requestFocus() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceCard, InlyRadius.bannerShape)
            .inlyContrastBorder(InlyRadius.bannerShape)
            .padding(horizontal = InlySpacing.m, vertical = InlySpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyIconImage(InlyIcon.SEARCH, contentDescription = null, tint = colors.textSecondary)
        Box(modifier = Modifier.weight(1f)) {
            BasicTextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                textStyle = InlyTheme.typography.body.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(),
                decorationBox = { inner ->
                    if (text.isEmpty()) InlyText(text = prompt, color = colors.textSecondary, maxLines = 1)
                    inner()
                },
            )
        }
        if (text.isNotEmpty()) {
            InlyIconButton(
                icon = InlyIcon.CLOSE,
                contentDescription = clearLabel,
                onClick = { onTextChange("") },
                style = InlyIconButtonStyle.MUTED,
            )
        }
    }
}

@InlyPreviews
@Composable
private fun InlySearchFieldPreview() {
    InlyPreviewSurface {
        InlySearchField(text = "", onTextChange = {}, prompt = "Search", clearLabel = "Clear")
        InlySearchField(text = "station", onTextChange = {}, prompt = "Search", clearLabel = "Clear")
    }
}
