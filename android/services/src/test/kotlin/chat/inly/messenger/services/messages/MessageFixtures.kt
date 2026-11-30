/*
 * MessageFixtures.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: собирает записи ленты и сообщения для тестов сообщений: чужое, своё, с вложением.
 * Зачем: тесты читаются как сценарии, а не как списки из двадцати полей.
 * Связи: пользуются MessageMergeTest, MessagesStoreTest и BackendMessagesServiceTest.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery

/** Чат из примеров. */
internal const val CHAT = "chat-1"

/** Запись ленты: чужое сообщение [id] с текстом [text] и курсором [seq]. */
internal fun incomingItem(id: String, seq: Long, text: String? = "Привет", createdAt: Long = seq): MessageFeedItem =
    MessageFeedItem(
        id = id,
        seq = seq,
        contactId = CHAT,
        outgoing = false,
        clientId = null,
        text = text,
        sourceLanguage = "ru",
        targetLanguage = "en",
        replyTo = null,
        forwarded = false,
        createdAt = createdAt,
        editedAt = null,
        deleted = false,
        deliveredAt = null,
        readAt = null,
        reactionMine = null,
        reactionPeer = null,
        pinned = null,
        attachment = null,
    )

/** Последняя порция ленты из одной записи [item]: курсор — её курсор. */
internal fun onePage(item: MessageFeedItem): MessageFeedPage =
    MessageFeedPage(listOf(item), next = item.seq, more = false)

/** Запись ленты своего сообщения: после ответа сервера id сервера и `client_id` [clientId]. */
internal fun outgoingItem(id: String, clientId: String, seq: Long, deliveredAt: Long? = null): MessageFeedItem =
    incomingItem(id, seq, text = null).copy(outgoing = true, clientId = clientId, deliveredAt = deliveredAt)

/** Своё сообщение, ещё не принятое сервером. */
internal fun sendingMessage(clientId: String, text: String, createdAt: Long = 1): ChatMessage =
    ChatMessage(
        id = clientId,
        clientId = clientId,
        contactId = CHAT,
        outgoing = true,
        text = text,
        createdAt = createdAt,
        delivery = MessageDelivery.SENDING,
    )

/** Фото с данными сервера. */
internal fun photo(serverId: String = "att-1", available: Boolean = true): ChatAttachment =
    ChatAttachment(
        kind = AttachmentKind.IMAGE,
        mime = "image/jpeg",
        size = 2_048,
        width = 640,
        height = 480,
        serverId = serverId,
        available = available,
    )
