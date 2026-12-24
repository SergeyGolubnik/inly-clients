/*
 * InlyTextField.kt
 * Inly Android · Кит «Sova» · Компоненты · Управление
 *
 * Что делает: поле ввода короткого текста (город, имя) — заглавная буква у слов, без автоисправления, одна строка.
 * Зачем: город вручную на экране «Возможности» вводится как название, а не как фраза; рамка и курсор — цвета кита.
 * Связи: используют экраны (`:features`); аналог iOS — `TextField` в форме.
 */

package chat.inly.messenger.designsystem.components.controls

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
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
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyRadius

/**
 * Поле короткого текста. `placeholder` — подсказка в пустом поле; `keyboardOptions` — своя клавиатура (слова резервной
 * фразы — латиница без заглавных, C-0050); `singleLine = false` — длинный текст переносится, поле растёт.
 */
@Composable
public fun InlyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions(
        capitalization = KeyboardCapitalization.Words,
        autoCorrectEnabled = false,
        imeAction = ImeAction.Done,
    ),
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = true,
) {
    // Палитра темы: рамка в фокусе и курсор — акцент.
    val colors = InlyTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        textStyle = InlyTheme.typography.body,
        placeholder = { InlyText(text = placeholder, color = colors.textSecondary, maxLines = 1) },
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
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
private fun InlyTextFieldPreview() {
    // Введённый город образца.
    var city by remember { mutableStateOf("") }
    InlyPreviewSurface {
        InlyTextField(
            value = city,
            onValueChange = { city = it },
            placeholder = stringResource(R.string.chat_composer_placeholder),
        )
    }
}
