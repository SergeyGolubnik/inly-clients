/*
 * InlyFormControls.kt
 * Inly Android · Дизайн-система · Десктоп
 *
 * Что делает: элементы компактной формы для клавиатуры и мыши.
 * Зачем: поля, отметки и подписи должны читать одну палитру в обеих темах.
 * Связи: InlyDesktopTheme, ShoppingPane.
 */

package chat.inly.messenger.designsystem.desktop

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import chat.inly.desktop.InlyDesktop
import chat.inly.desktop.InlyDesktopTheme
import chat.inly.messenger.designsystem.tokens.InlyTextStyle

/** По умолчанию подпись использует основной размер текста. */
@Composable
internal fun InlyLabel(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    style: TextStyle = InlyDesktop.typography.style(InlyTextStyle.BODY),
    textDecoration: TextDecoration? = null,
) {
    Text(text, modifier = modifier, color = color, style = style, textDecoration = textDecoration)
}

/** Ненавязчивое действие у поля или в строке. */
@Composable
internal fun InlyQuietAction(onClick: () -> Unit, enabled: Boolean = true, label: @Composable () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) { label() }
}

/** Меню действий с текстовыми подписями. Выбираем пункт только у открытого меню. */
@Composable
internal fun InlyActionMenu(
    expanded: Boolean,
    labels: List<String>,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        labels.forEachIndexed { index, label ->
            DropdownMenuItem(text = { Text(label) }, onClick = { onSelect(index) })
        }
    }
}

/** Интерактивна вся строка. Сам флажок отображает выбранное состояние. */
@Composable
internal fun InlyCheckmark(checked: Boolean) {
    // Цвет границы и цвет заливки по теме.
    val colors = InlyDesktop.colors
    Checkbox(
        checked = checked,
        onCheckedChange = null,
        colors = CheckboxDefaults.colors(checkedColor = colors.accent, uncheckedColor = colors.textSecondary),
    )
}

/** Однострочный ввод с подсказкой и акцентом при фокусе. */
@Composable
internal fun InlyLineInput(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
) {
    // Активный курсор и фон поля из палитры.
    val colors = InlyDesktop.colors
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(hint, color = colors.textSecondary) },
        modifier = modifier,
        singleLine = true,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceCard,
            unfocusedContainerColor = colors.surfaceCard,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary,
            focusedIndicatorColor = colors.accent,
            unfocusedIndicatorColor = colors.surfaceCardStroke,
            cursorColor = colors.accent,
        ),
    )
}

/** Десктопная форма с выбранной строкой и редактированием. */
@Preview
@Composable
private fun InlyFormControlsPreview() {
    InlyDesktopTheme {
        Row {
            InlyActionMenu(expanded = true, labels = listOf("OK"), onDismiss = {}, onSelect = {})
            InlyCheckmark(checked = true)
            InlyLineInput(value = "Tea", onValueChange = {}, hint = "")
            InlyQuietAction(onClick = {}) { InlyLabel("OK", color = InlyDesktop.colors.accent) }
        }
    }
}
