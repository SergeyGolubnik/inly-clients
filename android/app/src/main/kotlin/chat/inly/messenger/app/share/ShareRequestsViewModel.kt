/*
 * ShareRequestsViewModel.kt
 * Inly Android · App · Поделиться
 *
 * Что делает: сообщает корню, что есть присланное содержимое и пора открыть выбор получателя, и отдаёт его выбору.
 * Зачем: навигация вкладок живёт в Compose, а интент — в Activity; ViewModel — мост между ними.
 * Связи: читает ShareInbox; пользуется AppRoot и ContactSheetsFactory.
 */

package chat.inly.messenger.app.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.features.communication.chat.ChatShare
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * ViewModel присланного содержимого.
 *
 * @property inbox ящик присланного.
 */
class ShareRequestsViewModel(private val inbox: ShareInbox) : ViewModel() {
    /** Есть присланное содержимое: корень открывает выбор получателя. */
    val hasShare: StateFlow<Boolean> = inbox.pending
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Забирает содержимое для выбранного контакта; ящик пустеет. */
    fun take(): ChatShare = inbox.take() ?: ChatShare()

    /** Выбор получателя закрыт без выбора: содержимое не нужно. */
    fun onCancel() {
        inbox.clear()
    }
}
