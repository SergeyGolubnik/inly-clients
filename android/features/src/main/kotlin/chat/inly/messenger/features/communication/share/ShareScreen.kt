/*
 * ShareScreen.kt
 * Inly Android · Features · Общение · Выбор получателя
 *
 * Что делает: экран «Переслать»: список контактов, из которых выбирают, кому отправить присланное другим приложением
 * содержимое; выбор открывает чат с подставленным текстом или файлом.
 * Зачем: «Поделиться» из галереи, файлов и браузера (ADR-0037 iOS) должно вести к нужному собеседнику в два касания.
 * Связи: ChatsViewModel (те же контакты, что во вкладке «Чаты»), ChatsListSection; открывает AppRoute.Chat.
 */

package chat.inly.messenger.features.communication.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.communication.chats.ChatsViewModel
import chat.inly.messenger.features.communication.chats.views.ChatsListSection
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData

/** Выбор получателя: [onChoose] получает id контакта, [onClose] закрывает экран. */
@Composable
public fun ShareScreen(
    viewModel: ChatsViewModel,
    onChoose: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Контакты; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    InlySheetScaffold(
        title = stringResource(R.string.chat_forward_title),
        modifier = modifier,
        closeTitle = stringResource(R.string.common_action_close),
        onClose = onClose,
    ) {
        if (state.rows.isEmpty()) {
            InlyHintText(text = stringResource(R.string.chat_forward_empty))
        } else {
            ChatsListSection(
                rows = state.rows,
                onOpen = onChoose,
                onTogglePin = null,
            )
        }
    }
}

@InlyPreviews
@Composable
private fun ShareScreenPreview() {
    InlyTheme {
        ShareScreen(
            viewModel = viewModel { CommunicationPreviewData.chatsViewModel() },
            onChoose = {},
            onClose = {},
        )
    }
}
