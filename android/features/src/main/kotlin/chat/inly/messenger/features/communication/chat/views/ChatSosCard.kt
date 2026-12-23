/*
 * ChatSosCard.kt
 * Inly Android · Экраны · Чат
 *
 * Что делает: карточка SOS и отбоя вместо текста (C-0117).
 * Зачем: просьбу о помощи видно сразу, а отменённая не пугает.
 * Связи: рамка — ChatCardFrame, данные — ChatSosUi; рисует ChatBubbleItem.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.features.communication.chat.model.ChatSosUi
import chat.inly.messenger.features.communication.preview.ChatPreviewData
import chat.inly.messenger.models.messages.SosKind

/** Карточка [sos] строки [row]; долгое касание — меню ([onMenu]). */
@Composable
internal fun ChatSosCard(row: ChatMessageRow, sos: ChatSosUi, actions: ChatMessageActions, onMenu: () -> Unit) {
    val colors = InlyTheme.colors
    // Красным — только SOS, который ещё в силе.
    val urgent = sos.kind == SosKind.ON && !sos.ended
    ChatCardFrame(row = row, actions = actions, onClick = onMenu, onMenu = onMenu) {
        if (sos.kind == SosKind.ON) {
            InlyText(
                text = stringResource(R.string.sos_title),
                style = InlyTheme.typography.screenTitle,
                color = if (urgent) colors.error else colors.textSecondary,
            )
        }
        InlyText(
            text = stringResource(if (sos.kind == SosKind.ON) R.string.sos_cardOn else R.string.sos_cardOff),
            style = InlyTheme.typography.pageTitle,
            color = if (sos.ended) colors.textSecondary else colors.textPrimary,
        )
        if (sos.ended) InlyText(text = stringResource(R.string.sos_cardEnded), style = InlyTheme.typography.headline)
        InlyText(text = sos.time.resolve(), color = colors.textSecondary)
        ChatCardStatus(row, actions)
    }
}

@InlyPreviews
@Composable
private fun ChatSosCardPreview() {
    InlyPreviewSurface {
        val row = ChatPreviewData.state.entries.filterIsInstance<ChatEntry.Message>().first().row
        ChatSosCard(row, ChatSosUi(SosKind.ON, ended = false, time = UiText.Raw("18:05")), ChatMessageActions()) {}
        ChatSosCard(row, ChatSosUi(SosKind.ON, ended = true, time = UiText.Raw("18:05")), ChatMessageActions()) {}
    }
}
