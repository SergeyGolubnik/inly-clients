/*
 * MessagesState.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: состояние сообщений для экранов: история по контактам, кто печатает, кто в сети, идёт ли синхронизация.
 * Зачем: список «Чаты» и экран чата строятся из одного значения и обновляются сами; сеть и диск скрыты внутри сервиса.
 * Связи: отдаёт MessagesSession.state; строит MessagesCore из истории и текущего состояния канала.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ChatMessage

/**
 * Состояние сообщений.
 *
 * @property chats сообщения по id контакта, старые первыми.
 * @property typing контакты, которые печатают сейчас.
 * @property presence «в сети» контактов; нет записи — не известно или скрыто.
 * @property isSyncing идёт синхронизация ленты.
 */
public data class MessagesState(
    val chats: Map<String, List<ChatMessage>> = emptyMap(),
    val typing: Set<String> = emptySet(),
    val presence: Map<String, PeerPresence> = emptyMap(),
    val isSyncing: Boolean = false,
) {
    /** Сообщения чата [contactId], старые первыми. */
    public fun messages(contactId: String): List<ChatMessage> = chats[contactId].orEmpty()

    /** Сколько непрочитанных чужих сообщений в чате [contactId]. */
    public fun unread(contactId: String): Int = messages(contactId).count(ChatMessage::isUnread)
}
