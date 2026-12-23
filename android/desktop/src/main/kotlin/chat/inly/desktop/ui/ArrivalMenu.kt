/*
 * ArrivalMenu.kt
 * Inly Android · Десктоп · Чат
 *
 * Что делает: выбор фразы и статус отправки под своей фразой.
 * Зачем: отправитель должен видеть, что сообщение пока ждёт сети.
 * Связи: ChatPane, DesktopAppState, DesktopStrings.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.desktop.InlyActionMenu
import chat.inly.messenger.designsystem.desktop.InlyLabel
import chat.inly.messenger.designsystem.desktop.InlyQuietAction
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.MessageFailure

/** При смене выбора не использовать состав прежней группы даже на один кадр. */
internal fun arrivalTarget(key: String?, contacts: List<Contact>, group: GroupEntry?): String? =
    key?.takeIf { id ->
        if (GroupChat.isGroup(id)) {
            group != null && group.group.chatKey == id && !group.group.isChannel && group.group.memberCount > 1
        } else {
            contacts.any { it.id == id && !it.deleted && !it.blocked }
        }
    }

/** Смена чата сбрасывает меню. Сразу закрываем выбор до первого вызова сервиса. */
@Composable
internal fun ArrivalMenu(target: String, onSend: (String, String) -> Unit, simple: Boolean = false) {
    // Меню принадлежит только тому чату, из которого его открыли.
    var open by remember(target) { mutableStateOf(false) }
    // Подпись и отправляемая фраза берутся из одной локали.
    val phrases = DesktopStrings.arrivalPhrases
    Box {
        if (simple) {
            SimpleAction(phrases.first(), DesktopIcon.HOME) { open = true }
        } else {
            InlyQuietAction(onClick = { open = true }) {
                InlyLabel(DesktopStrings.arrivalMenu, InlyDesktop.colors.accent, style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE_EMPHASIZED))
            }
        }
        InlyActionMenu(open, phrases.map(DesktopStrings::arrivalSend), onDismiss = { open = false }) { index ->
            if (open) {
                open = false
                onSend(target, phrases[index])
            }
        }
    }
}

/** Часы вместо знака ошибки при ожидании сети. */
internal val ChatMessage.waitingForNetwork: Boolean
    get() = sealedOnly && location?.ended != true && delivery == MessageDelivery.FAILED && failureCode == MessageFailure.NETWORK.code

/** Сервер подтвердил отправку, квитанция подтверждает доставку. В группе чтение может быть частичным. */
internal fun ChatMessage.arrivalStatus(): String? = when {
    !outgoing || !sealedOnly || deleted -> null
    waitingForNetwork -> DesktopStrings.arrivalWaiting
    delivery == MessageDelivery.FAILED -> DesktopStrings.arrivalFailed
    delivery == MessageDelivery.SENDING -> DesktopStrings.arrivalSending
    readAt != null && GroupChat.isGroup(contactId) -> DesktopStrings.arrivalGroupRead
    readAt != null -> DesktopStrings.arrivalRead
    deliveredAt != null -> DesktopStrings.arrivalDelivered
    else -> DesktopStrings.arrivalSent
}

/** Повтор берёт исходное сообщение с диска, без нового времени и client_id. */
@Composable
internal fun ArrivalStatus(message: ChatMessage, onRetry: ((ChatMessage) -> Unit)?) {
    // Пояснение только для своих быстрых сообщений.
    val status = message.arrivalStatus() ?: return
    val failed = message.delivery == MessageDelivery.FAILED
    val colors = InlyDesktop.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
        InlyLabel(
            text = status,
            style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
            color = if (failed && !message.waitingForNetwork) colors.error else colors.textSecondary,
        )
        if (failed && onRetry != null && MessageFailure.fromCode(message.failureCode).isRetryable) {
            InlyQuietAction(onClick = { onRetry(message) }) {
                InlyLabel(DesktopStrings.retry, color = colors.accent)
            }
        }
    }
}
