/*
 * ChatOpenViewModelTest.kt
 * Inly Android · App · Тесты · Сообщения
 *
 * Что делает: проверяет мост «касание уведомления → открыть чат»: просьба появляется у корня, повторная заменяет
 * прежнюю, после перехода гаснет.
 * Зачем: касание уведомления сообщения должно открывать именно чат этого контакта, один раз.
 * Связи: проверяет ChatOpenInbox и ChatOpenViewModel.
 */

package chat.inly.messenger.app.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Тесты просьбы «открыть чат». */
class ChatOpenViewModelTest {
    /** Ящик под проверкой и ViewModel над ним. */
    private val inbox = ChatOpenInbox()

    /** ViewModel корня. */
    private val viewModel = ChatOpenViewModel(inbox)

    /** Просьба видна корню, новая заменяет старую, «обработано» её гасит. */
    @Test
    fun requestIsOfferedReplacedAndCleared() {
        // Дано: просьб нет.
        assertNull(viewModel.requested.value)

        // Когда: пришли касания двух уведомлений подряд.
        inbox.offer("anna")
        inbox.offer("boris")

        // Тогда: открывается последний чат.
        assertEquals("boris", viewModel.requested.value)

        // Когда: корень открыл чат.
        viewModel.onHandled()

        // Тогда: просьбы нет.
        assertNull(viewModel.requested.value)
    }
}
