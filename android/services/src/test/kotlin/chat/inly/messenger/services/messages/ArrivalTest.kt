/*
 * ArrivalTest.kt
 * Inly Android · Services · Тесты
 *
 * Что делает: проверяет отдельную отправку фразы и её повтор после запуска.
 * Зачем: время нажатия и требование E2EE нельзя терять в очереди.
 * Связи: MessageSenderImpl, MessagesStore, MessageRow, MessagesRig.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ArrivalKind
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.messages.history.MessageRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Быстрый текст и его очередь на телефоне и десктопе. */
class ArrivalTest {
    /** Файлы временной истории. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Время корутин теста. */
    private val dispatcher = StandardTestDispatcher()

    /** Сервис с управляемой связью. */
    private val rig by lazy { MessagesRig(folder.root, dispatcher) }

    /** Остановить фоновые задачи. */
    @After
    fun stop() = rig.close()

    /** Восстановление с диска и повтор на следующий день не меняют произнесённую фразу. */
    @Test
    fun originalTimeAndIdSurviveRestart() = runTest(dispatcher) {
        rig.prefs.setDraft("family", "keep")
        rig.backend.sendFailure = BackendError.Network
        assertEquals(MessageFailure.NETWORK, rig.service.sendArrival("Home", "family", ArrivalKind.HOME))
        // Проверяем отдельно преобразование Room и восстановление из локального архива.
        val first = rig.backend.sent.single()
        // Карточка: фраза без времени и то же мгновение со смещением пояса (C-0121).
        val mark = checkNotNull(first.arrivalMark)
        assertEquals(ArrivalKind.HOME to "Home", mark.kind to mark.phrase)
        assertTrue(mark.isValid)
        assertTrue(first.arrival && !first.silent && !first.forwarded)
        assertNull(first.replyTo)
        assertNull(first.deliverAt)
        assertTrue(first.text.matches(Regex("Home · [0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}")))
        // Проверяем все поля сообщения, включая требование шифрования.
        val row = rig.store.messages("family").single()
        assertEquals(row, MessageRow.of(StoredMessage.of(row)).toStored().toModel())
        // Восстановление истории после остановки приложения.
        val store = MessagesStore(rig.history, rig.files, rig.scope, io = Dispatchers.Unconfined)
        // Сохраняем прежние зависимости, но подключаем заново открытую историю.
        val parts = MessagesParts(store, rig.backend, rig.attachments, rig.prefs, rig.parts.env, rig.clock)
        // Повтор с чистым состоянием канала.
        val core = MessagesCore(parts, rig.scope)
        // Очередь берёт строки только из восстановленного архива.
        val sender = MessageSenderImpl(core, AttachmentUploader(core))
        rig.clock.advanceDays(1)
        rig.backend.sendFailure = null
        sender.resendPending()
        sender.resendPending()
        assertEquals(listOf(first, first), rig.backend.sent)
        assertEquals("keep", rig.prefs.prefs.value.drafts["family"])
        // После двух запусков очереди сообщение одно.
        val sent = store.messages("family").single()
        assertTrue(sent.arrival)
        assertEquals(MessageDelivery.SENT, sent.delivery)
        assertTrue(store.messages("other").isEmpty())
    }

    /** По тексту обычного сообщения шаблон не угадываем. */
    @Test
    fun ordinaryTextIsNotAnArrival() = runTest(dispatcher) {
        assertEquals(MessageFailure.REJECTED, rig.service.sendArrival(" ", "family"))
        assertEquals(MessageFailure.REJECTED, rig.service.sendArrival("x".repeat(81), "family"))
        rig.service.send("Home", "family")
        assertFalse(rig.backend.sent.single().arrival)
    }
}
