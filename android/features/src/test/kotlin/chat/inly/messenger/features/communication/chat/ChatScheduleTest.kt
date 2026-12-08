/*
 * ChatScheduleTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет отложенные сообщения (C-0069): выбор времени отправляет текст через `sendLater` и чистит поле,
 * отложенное не стоит в ленте, а лежит в списке «Запланировано», «Отправить сейчас» переносит на `null`, время ближе
 * минуты не принимается.
 * Зачем: ADR-076 — отложенное собеседник не видит до срока, поэтому лишняя строка в ленте или отправка «мимо окна»
 * путают обоих.
 * Связи: ChatViewModel, ChatStateBuilder; фейки — ChatRig (сообщения :services).
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.messages.MessagesState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты отложенных сообщений. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatScheduleTest {
    /** Чат под тестом: сообщения, контакты и метки из фейков. */
    private val rig = ChatRig()

    /** Главный диспетчер — немедленный диспетчер теста. */
    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Выбранное время: текст уходит через `sendLater`, поле пустое, лист закрыт. */
    @Test
    fun pickSendsLaterAndClearsField() = runTest {
        // Дано: в поле текст, открыт лист выбора времени.
        val model = rig.model().also { collect(it) }
        model.composer.onTextChange("С днём рождения!")
        model.composer.onSendLater()
        assertTrue(model.uiState.value.scheduleSheet)

        // Когда: выбрано время через час.
        val at = rig.clock.seconds + HOUR
        model.composer.onSchedulePick(at)

        // Тогда: сервис получил отложенную отправку, поле пустое, лист закрыт.
        assertEquals(listOf("sendLater:${ChatRig.CHAT}:$at"), rig.messages.calls.filter { it.startsWith("sendLater") })
        assertEquals("", model.uiState.value.composer.text)
        assertFalse(model.uiState.value.scheduleSheet)
    }

    /** Отложенное — не в ленте, а в списке «Запланировано»; лента показывает только отправленное. */
    @Test
    fun scheduledIsListedNotInFeed() = runTest {
        // Дано: в чате обычное сообщение и своё отложенное.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                ChatRig.CHAT to listOf(
                    rig.incoming("i1", "Привет"),
                    scheduled("m1", "Позже", rig.clock.seconds + HOUR),
                ),
            ),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Когда: состояние собрано.
        val state = model.uiState.value

        // Тогда: в ленте только обычное, отложенное — в списке.
        assertEquals(listOf("i1"), rig.messageIds(model))
        assertEquals(listOf("m1"), state.scheduled.map { it.id })
        assertEquals(rig.clock.seconds + HOUR, state.scheduled.single().deliverAt)
    }

    /** Удалённое до отправки не ушло собеседнику: его нет ни в ленте («Сообщение удалено»), ни в списке. */
    @Test
    fun deletedScheduledIsNowhere() = runTest {
        // Дано: обычное сообщение и отложенное, удалённое до отправки.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                ChatRig.CHAT to listOf(
                    rig.incoming("i1", "Привет"),
                    scheduled("m1", "Позже", rig.clock.seconds + HOUR).copy(deleted = true, text = null),
                ),
            ),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Тогда: в ленте только обычное, список пуст.
        assertEquals(listOf("i1"), rig.messageIds(model))
        assertEquals(emptyList<String>(), model.uiState.value.scheduled.map { it.id })
    }

    /** «Отправить сейчас» переносит отложенное на `null`, список закрыт. */
    @Test
    fun sendNowReschedulesToNull() = runTest {
        // Дано: одно отложенное, открыт список.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(ChatRig.CHAT to listOf(scheduled("m1", "Позже", rig.clock.seconds + HOUR))),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }
        model.onScheduledOpen()
        assertTrue(model.uiState.value.scheduledList)

        // Когда: выбрано «Отправить сейчас».
        model.onScheduledSendNow("m1")

        // Тогда: перенос на `null`; список остаётся — он закроется сам, когда отложенных не станет.
        assertEquals(listOf("reschedule:m1:null"), rig.messages.calls.filter { it.startsWith("reschedule") })
        assertTrue(model.uiState.value.scheduledList)
    }

    /** Время ближе минуты — не отправляется: уведомление, лист открыт, текст остался в поле. */
    @Test
    fun tooSoonIsRefused() = runTest {
        // Дано: текст в поле и открытый лист выбора времени.
        val model = rig.model().also { collect(it) }
        model.composer.onTextChange("Слишком рано")
        model.composer.onSendLater()

        // Когда: выбрано время через полминуты.
        model.composer.onSchedulePick(rig.clock.seconds + HALF_MINUTE)

        // Тогда: отправки нет, человек видит уведомление, лист и текст на месте.
        assertTrue(rig.messages.calls.none { it.startsWith("sendLater") })
        assertNotNull(model.uiState.value.notice)
        assertTrue(model.uiState.value.scheduleSheet)
        assertEquals("Слишком рано", model.uiState.value.composer.text)
    }

    /** «Изменить время»: выбор времени у открытого листа переносит отложенное, а не отправляет новое. */
    @Test
    fun changeTimeReschedules() = runTest {
        // Дано: одно отложенное, у него открыт лист «Изменить время».
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(ChatRig.CHAT to listOf(scheduled("m1", "Позже", rig.clock.seconds + HOUR))),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }
        model.onScheduledChangeTime("m1")
        assertTrue(model.uiState.value.scheduleSheet)
        assertEquals("m1", model.uiState.value.rescheduleId)

        // Когда: выбрано новое время.
        val at = rig.clock.seconds + HOUR * 2
        model.composer.onSchedulePick(at)

        // Тогда: перенос отложенного, новой отправки нет.
        assertEquals(listOf("reschedule:m1:$at"), rig.messages.calls.filter { it.startsWith("reschedule") })
        assertTrue(rig.messages.calls.none { it.startsWith("sendLater") })
        assertFalse(model.uiState.value.scheduleSheet)
    }

    /** Подписка на состояние чата: без неё `stateIn` не собирает ленту. */
    private fun TestScope.collect(model: ChatViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
    }

    /** Своё отложенное сообщение [id] с временем [deliverAt], секунды Unix (C-0069). */
    private fun scheduled(id: String, text: String, deliverAt: Long): ChatMessage =
        rig.outgoing(id, text).copy(deliverAt = deliverAt)

    /** Значения тестов. */
    private companion object {
        /** Час, секунды. */
        const val HOUR = 3_600L

        /** Полминуты, секунды: время ближе минуты сервер не принимает. */
        const val HALF_MINUTE = 30L
    }
}
