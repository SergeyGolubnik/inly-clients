/*
 * ChatOpenViewModel.kt
 * Inly Android · App · Сообщения
 *
 * Что делает: сообщает корню, какой чат открыть по касанию уведомления, и гасит просьбу после перехода.
 * Зачем: навигация вкладок живёт в Compose, а интент — в Activity; ViewModel — мост между ними.
 * Связи: читает ChatOpenInbox; пользуется AppRoot и MainTabScaffold.
 */

package chat.inly.messenger.app.messages

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.StateFlow

/**
 * ViewModel просьбы открыть чат.
 *
 * @property inbox ящик просьбы.
 */
open class ChatOpenViewModel(private val inbox: ChatOpenInbox) : ViewModel() {
    /** Контакт чата, который просят открыть; `null` — просьбы нет. */
    val requested: StateFlow<String?> = inbox.pending

    /** Чат открыт: просьба гаснет. */
    fun onHandled() {
        inbox.clear()
    }
}

/** ViewModel просьбы открыть звонок из карточки контакта телефона (C-0018): свой ящик, тот же порядок. */
class CallOpenViewModel(inbox: ChatOpenInbox) : ChatOpenViewModel(inbox)
