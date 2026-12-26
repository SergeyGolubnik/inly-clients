/*
 * InlyInputDialog.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: окно с полем ввода: заголовок, поле, пояснение под ним, кнопки «Сохранить» и «Отмена».
 * Зачем: «Как записать?» после добавления контакта и «Переименовать»; имя живёт только на телефоне (ADR-0034 iOS) —
 * пояснение под полем говорит об этом.
 * Связи: используют экраны :features; поле — InlyTextField, Material 3 — только здесь, в ките.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import chat.inly.messenger.designsystem.components.controls.InlyTextField
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyReadingWindow
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Окно с полем ввода. [initial] — начальный текст; [onConfirm] получает введённое; [onDismiss] — «Отмена», «Назад» и
 * касание мимо. [footnote] — пояснение под полем.
 */
@Composable
public fun InlyInputDialog(
    title: String,
    footnote: String,
    placeholder: String,
    initial: String,
    confirmTitle: String,
    dismissTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Палитра темы и введённый текст.
    val colors = InlyTheme.colors
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { InlyReadingWindow { InlyText(text = title, style = InlyTheme.typography.headline) } },
        text = {
            InlyReadingWindow {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
                ) {
                    InlyTextField(value = text, onValueChange = { text = it }, placeholder = placeholder)
                    InlyHintText(text = footnote)
                }
            }
        },
        confirmButton = {
            InlyReadingWindow {
                TextButton(onClick = { onConfirm(text) }) {
                    InlyText(
                        text = confirmTitle,
                        style = InlyTheme.typography.subheadlineEmphasized,
                        color = colors.accent,
                    )
                }
            }
        },
        dismissButton = {
            InlyReadingWindow {
                TextButton(onClick = onDismiss) {
                    InlyText(text = dismissTitle, style = InlyTheme.typography.subheadline, color = colors.accent)
                }
            }
        },
        containerColor = colors.surfaceCard,
    )
}

@InlyPreviews
@Composable
private fun InlyInputDialogPreview() {
    InlyPreviewSurface {
        InlyInputDialog(
            title = "Name",
            footnote = "Only you see this name",
            placeholder = "Name",
            initial = "Anna",
            confirmTitle = "Save",
            dismissTitle = "Cancel",
            onConfirm = {},
            onDismiss = {},
        )
    }
}
