/*
 * InlyUrlField.kt
 * Inly Android · Кит «Sova» · Компоненты · Управление
 *
 * Что делает: поле ввода адреса — клавиатура адресов, без автоисправления и заглавных букв.
 * Зачем: адрес сервера в отладочных настройках вводится без «помощи» клавиатуры.
 * Связи: используют экраны настроек (только отладка); аналог iOS — InlyURLField.swift.
 */

package chat.inly.messenger.designsystem.components.controls

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyRadius

/** Поле адреса. `placeholder` — пример адреса в пустом поле. */
@Composable
public fun InlyUrlField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    // Палитра темы: рамка в фокусе и курсор — акцент.
    val colors = InlyTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        textStyle = InlyTheme.typography.body,
        placeholder = { InlyText(text = placeholder, color = colors.textSecondary, maxLines = 1) },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done,
        ),
        singleLine = true,
        shape = InlyRadius.languageChipShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.surfaceCardStroke,
            cursorColor = colors.accent,
        ),
    )
}

@InlyPreviews
@Composable
private fun InlyUrlFieldPreview() {
    // Введённый адрес образца.
    var address by remember { mutableStateOf("") }
    InlyPreviewSurface {
        InlyUrlField(
            value = address,
            onValueChange = { address = it },
            placeholder = stringResource(R.string.chat_composer_placeholder),
        )
    }
}
