/*
 * InlyConfirmDialog.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: окно подтверждения поверх экрана: заголовок, текст, кнопка действия и кнопка отказа; разрушительное
 * действие — красным.
 * Зачем: объяснение перед системным запросом разрешения (политика Play о персональных данных), «Удалить мои
 * данные», «Забыть всё» — одним видом; аналог `alert` / `confirmationDialog` iOS.
 * Связи: используют экраны (`:features`); Material 3 — только здесь, в ките.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyReadingWindow
import chat.inly.messenger.designsystem.theme.InlyTheme

/**
 * Окно подтверждения. [onConfirm] — кнопка [confirmTitle], [onDismiss] — кнопка [dismissTitle], «Назад» и касание мимо.
 * [destructive] — действие необратимо, кнопка красная.
 */
@Composable
public fun InlyConfirmDialog(
    title: String,
    message: String,
    confirmTitle: String,
    dismissTitle: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    // Палитра темы.
    val colors = InlyTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { InlyReadingWindow { InlyText(text = title, style = InlyTheme.typography.headline) } },
        text = { InlyReadingWindow { InlyText(text = message, style = InlyTheme.typography.callout) } },
        confirmButton = {
            InlyReadingWindow {
                TextButton(onClick = onConfirm) {
                    InlyText(
                        text = confirmTitle,
                        style = InlyTheme.typography.subheadlineEmphasized,
                        color = if (destructive) colors.error else colors.accent,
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
private fun InlyConfirmDialogPreview() {
    InlyPreviewSurface {
        InlyConfirmDialog(
            title = stringResource(R.string.chat_delete_title),
            message = stringResource(R.string.chat_list_deleteConfirm),
            confirmTitle = stringResource(R.string.common_action_delete),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = {},
            onDismiss = {},
            destructive = true,
        )
    }
}
