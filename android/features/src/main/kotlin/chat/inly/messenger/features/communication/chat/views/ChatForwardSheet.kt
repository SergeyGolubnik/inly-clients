/*
 * ChatForwardSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лист «Переслать»: контакты, кроме текущего; касание отправляет сообщение выбранному.
 * Зачем: пересылка живёт в чате, где сообщение, и не требует отдельного экрана.
 * Связи: ChatUiState.Forward, ChatSheetActions; кит — InlyBottomSheet, InlyContactRow.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.content.InlyContactRow
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.communication.chat.ChatUiState
import kotlinx.collections.immutable.persistentListOf

/** Лист «Переслать» по [forward]; ответы уходят в [actions]. */
@Composable
internal fun ChatForwardSheet(forward: ChatUiState.Forward, actions: ChatSheetActions, modifier: Modifier = Modifier) {
    InlyBottomSheet(
        title = stringResource(R.string.chat_forward_title),
        onDismiss = actions.onDismissForward,
        modifier = modifier,
        scrolls = true,
    ) {
        if (forward.rows.isEmpty()) {
            InlyHintText(text = stringResource(R.string.chat_forward_empty))
        }
        Column {
            forward.rows.forEach { row ->
                InlyContactRow(
                    title = row.title.resolve(),
                    subtitle = "",
                    initials = row.initials,
                    photo = row.photo,
                    onClick = { actions.onForward(row.id) },
                )
            }
        }
    }
}

@InlyPreviews
@Composable
private fun ChatForwardSheetPreview() {
    InlyTheme {
        ChatForwardSheet(
            forward = ChatUiState.Forward(
                messageId = "m1",
                rows = persistentListOf(
                    ChatUiState.ForwardRow("c2", UiText.Res(R.string.chat_you), initials = "A"),
                ),
            ),
            actions = ChatSheetActions(),
        )
    }
}
