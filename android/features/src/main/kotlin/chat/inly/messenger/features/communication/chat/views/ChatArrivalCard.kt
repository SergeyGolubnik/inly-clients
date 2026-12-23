/*
 * ChatArrivalCard.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: карточка отметки «Я дома / доехал» в ленте: крупный значок, фраза, местное время
 * отправителя и статус словами.
 * Зачем: пожилой человек и родственник видят главное без чтения мелкого текста (C-0121, ADR-104).
 * Связи: ChatBubbleItem, ChatCards; общий вид карточек — ChatCardFrame.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.model.ChatArrivalUi
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.features.communication.preview.ChatPreviewData
import chat.inly.messenger.models.messages.ArrivalKind

/** Карточка отметки [arrival] строки [row]; долгое касание — меню ([onMenu]). */
@Composable
internal fun ChatArrivalCard(
    row: ChatMessageRow,
    arrival: ChatArrivalUi,
    actions: ChatMessageActions,
    onMenu: () -> Unit,
) {
    ChatCardFrame(row = row, actions = actions, onClick = onMenu, onMenu = onMenu) {
        // Крупный шрифт переносит фразу под значок.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            ChatCardIcon(arrivalIcon(arrival.kind))
            Column {
                InlyText(text = arrival.phrase, style = InlyTheme.typography.pageTitle)
                InlyText(
                    text = arrival.time.resolve(),
                    style = InlyTheme.typography.body,
                    color = InlyTheme.colors.textSecondary,
                )
            }
        }
        ChatCardStatus(row, actions)
    }
}

@InlyPreviews
@Composable
private fun ChatArrivalCardPreview() {
    InlyPreviewSurface {
        val row = ChatPreviewData.state.entries.filterIsInstance<ChatEntry.Message>().first().row
        val arrival = ChatArrivalUi(ArrivalKind.HOME, "I\u2019m home", UiText.Raw("18:05"))
        ChatArrivalCard(row, arrival, ChatMessageActions()) {}
    }
}
