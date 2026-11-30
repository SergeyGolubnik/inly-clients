/*
 * ChatSearch.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: поиск по чату (поле над лентой, найденное касанием показывается в чате), переход к сообщению из цитаты
 * или закрепа с подсветкой на полторы секунды, закрытие уведомления и просьбы к экрану, конец прокрутки.
 * Зачем: поиск и переходы — Ф9c iOS; подсветка лежит в данных строки, чтобы ленивая лента её перерисовала (15.10 iOS).
 * Связи: ChatContext; пользуется ChatViewModel; аналог на iOS — ContactChatViewModel (search, showMessage).
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Поиск и переходы.
 *
 * @property ctx основа контроллеров.
 */
public class ChatSearch internal constructor(private val ctx: ChatContext) {
    /** Открыть поиск (меню шапки). */
    public fun onOpen() {
        ctx.update { it.copy(searchText = "") }
    }

    /** Закрыть поиск: снова вся лента. */
    public fun onClose() {
        ctx.update { it.copy(searchText = null) }
    }

    /** Запрос изменился. */
    public fun onTextChange(text: String) {
        ctx.update { it.copy(searchText = text) }
    }

    /** Касание найденного [row]: поиск закрывается, лента прокручивается к сообщению. */
    public fun onShowInChat(row: ChatMessageRow) {
        ctx.update { it.copy(searchText = null, scrollRequest = ChatEntry.messageEntryId(row.id)) }
    }

    /** Переход к сообщению [messageId] из цитаты или закрепа: прокрутка и подсветка. */
    public fun onShowMessage(messageId: String) {
        ctx.update { it.copy(scrollRequest = ChatEntry.messageEntryId(messageId), highlightedId = messageId) }
        ctx.scope.launch {
            delay(HIGHLIGHT_MILLIS)
            ctx.update { if (it.highlightedId == messageId) it.copy(highlightedId = null) else it }
        }
    }

    /** Лента прокручена к цели. */
    public fun onScrollHandled() {
        ctx.update { it.copy(scrollRequest = null) }
    }

    /** Просьба к экрану исполнена. */
    public fun onRequestHandled() {
        ctx.update { it.copy(request = null) }
    }

    /** Уведомление закрыто. */
    public fun onDismissNotice() {
        ctx.update { it.copy(notice = null) }
    }

    /** Значения поиска. */
    private companion object {
        /** Сколько держится подсветка перехода, мс. */
        const val HIGHLIGHT_MILLIS = 1_500L
    }
}
