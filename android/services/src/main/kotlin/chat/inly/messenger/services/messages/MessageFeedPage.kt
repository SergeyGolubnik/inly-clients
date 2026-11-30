/*
 * MessageFeedPage.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: одна порция ленты сообщений — записи, новый курсор и признак «есть ещё».
 * Зачем: синхронизация идёт порциями до конца, но не больше MessagesTuning.FEED_MAX_PAGES за проход.
 * Связи: возвращает MessagesBackend.feed; читает BackendMessagesService.
 */

package chat.inly.messenger.services.messages

/**
 * Порция ленты.
 *
 * @property items записи.
 * @property next курсор после порции.
 * @property more на сервере есть ещё записи.
 */
internal data class MessageFeedPage(val items: List<MessageFeedItem>, val next: Long, val more: Boolean)
