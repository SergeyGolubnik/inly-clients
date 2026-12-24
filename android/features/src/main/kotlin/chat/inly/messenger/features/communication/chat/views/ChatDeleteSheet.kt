/*
 * ChatDeleteSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лист «Удалить сообщение?»: «Удалить у меня», для своего свежего сообщения ещё «Удалить у всех»
 * и «Отмена».
 * Зачем: удаление у всех необратимо и видно собеседнику, поэтому выбор — отдельный лист, а закрытие смахиванием
 * ничего не удаляет.
 * Связи: ChatUiState.DeleteTarget, ChatSheetActions; кит — InlyBottomSheet, InlyDestructiveButton, InlyQuietButton.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyDestructiveButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.communication.chat.ChatUiState

/** Лист удаления [target]; выбор уходит в [actions]. */
@Composable
internal fun ChatDeleteSheet(
    target: ChatUiState.DeleteTarget,
    actions: ChatSheetActions,
    modifier: Modifier = Modifier,
) {
    InlyBottomSheet(
        title = stringResource(R.string.chat_delete_title),
        onDismiss = actions.onDismissDelete,
        modifier = modifier,
        scrolls = true,
    ) {
        InlyDestructiveButton(title = stringResource(R.string.chat_delete_forMe), onClick = actions.onDeleteForMe)
        if (target.canForEveryone) {
            InlyDestructiveButton(
                title = stringResource(R.string.chat_delete_forEveryone),
                onClick = actions.onDeleteForEveryone,
            )
        }
        InlyQuietButton(
            title = stringResource(R.string.common_action_cancel),
            onClick = actions.onDismissDelete,
            fullWidth = true,
        )
    }
}

@InlyPreviews
@Composable
private fun ChatDeleteSheetPreview() {
    InlyTheme {
        ChatDeleteSheet(
            target = ChatUiState.DeleteTarget("m1", canForEveryone = true),
            actions = ChatSheetActions(),
        )
    }
}
