/*
 * InlySecureField.kt
 * Inly Android · Кит «Sova» · Компоненты · Управление
 *
 * Что делает: поле ввода секрета — символы скрыты, без автоисправления, подсказок и заглавных букв.
 * Зачем: ключ разработчика в отладочной сборке вводится так, чтобы клавиатура его не запоминала и не правила.
 * Связи: используют экраны настроек (только отладка); аналог iOS — InlySecureField.swift.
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyRadius

/** Поле секрета. `placeholder` — подсказка в пустом поле, уже локализована. */
@Composable
public fun InlySecureField(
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
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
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
private fun InlySecureFieldPreview() {
    // Введённый текст образца.
    var secret by remember { mutableStateOf("") }
    InlyPreviewSurface {
        InlySecureField(
            value = secret,
            onValueChange = { secret = it },
            placeholder = stringResource(R.string.chat_composer_placeholder),
        )
    }
}
