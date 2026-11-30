/*
 * ChatOpenInbox.kt
 * Inly Android · App · Сообщения
 *
 * Что делает: держит просьбу «открыть чат с контактом» от касания уведомления, пока корень интерфейса не откроет чат.
 * Зачем: интент приходит в Activity, а навигация живёт в Compose; нужен мост, не теряющий контакт (как ShareInbox).
 * Связи: пишет MainActivity (MessageIntents); читает ChatOpenViewModel.
 */

package chat.inly.messenger.app.messages

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Ящик просьбы «открыть чат». */
class ChatOpenInbox {
    /** Контакт чата, который просят открыть; `null` — просьбы нет. */
    private val mutablePending = MutableStateFlow<String?>(null)

    /** Просьба для подписчиков. */
    val pending: StateFlow<String?> = mutablePending

    /** Кладёт просьбу открыть чат с [contactId]. */
    fun offer(contactId: String) {
        mutablePending.value = contactId
    }

    /** Просьба исполнена: ящик пустеет. */
    fun clear() {
        mutablePending.value = null
    }
}
