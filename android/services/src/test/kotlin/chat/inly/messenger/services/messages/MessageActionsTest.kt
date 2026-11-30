/*
 * MessageActionsTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет действия с сообщением: правка и удаление у всех (только своё отправленное), удаление у себя,
 * реакция с откатом при отказе сервера, общий закреп.
 * Зачем: действия не должны терять сообщение ни при отказе сервера, ни без сети.
 * Связи: проверяет MessageActionsImpl над MessagesRig.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.backend.BackendError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты действий с сообщением. */
@OptIn(ExperimentalCoroutinesApi::class)
class MessageActionsTest {
    /** Временная папка. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Диспетчер теста. */
    private val dispatcher = StandardTestDispatcher()

    /** Сервис над фейками. */
    private val rig by lazy { MessagesRig(folder.root, dispatcher) }

    /** Останавливает область теста. */
    @After
    fun tearDown() {
        rig.close()
    }

    /** Правка: новый текст на сервере и в истории, время правки известно. */
    @Test
    fun editChangesText() = runTest(dispatcher) {
        // Дано: отправленное своё сообщение.
        rig.store.insert(sent("s1", "Привет"))

        // Когда: изменено.
        val failure = rig.service.edit("s1", CHAT, "  Привет!  ")

        // Тогда: на сервер ушёл новый текст, в истории — тоже.
        assertNull(failure)
        assertEquals(listOf("s1" to "Привет!"), rig.backend.edits)
        // Сообщение после правки.
        val message = checkNotNull(rig.store.message(CHAT, "s1"))
        assertEquals("Привет!", message.text)
        assertEquals(rig.clock.seconds, message.editedAt)
    }

    /** Чужое, неотправленное, удалённое, пустое и то же самое не правятся и не уходят на сервер. */
    @Test
    fun editIgnoresInvalidTargets() = runTest(dispatcher) {
        // Дано: чужое, неотправленное и своё.
        rig.store.insert(sent("s1", "своё"))
        rig.store.insert(sent("p1", "чужое").copy(outgoing = false))
        rig.store.insert(sent("f1", "не ушло").copy(delivery = MessageDelivery.FAILED))

        // Когда: правки недопустимые.
        rig.service.edit("p1", CHAT, "новое")
        rig.service.edit("f1", CHAT, "новое")
        rig.service.edit("s1", CHAT, "   ")
        rig.service.edit("s1", CHAT, "своё")

        // Тогда: на сервер ничего не ушло.
        assertTrue(rig.backend.edits.isEmpty())
    }

    /** Удалить у всех можно только своё отправленное; после этого текста и вложения нет. */
    @Test
    fun deleteForEveryoneClearsBody() = runTest(dispatcher) {
        // Дано: своё отправленное и чужое сообщения.
        rig.store.insert(sent("s1", "секрет"))
        rig.store.insert(sent("p1", "чужое").copy(outgoing = false))

        // Когда: удалены оба.
        assertNull(rig.service.deleteForEveryone("s1", CHAT))
        assertNull(rig.service.deleteForEveryone("p1", CHAT))

        // Тогда: на сервере удалено только своё; в истории оно без текста.
        assertEquals(listOf("s1"), rig.backend.deletes)
        // Удалённое сообщение.
        val message = checkNotNull(rig.store.message(CHAT, "s1"))
        assertTrue(message.deleted)
        assertNull(message.text)
    }

    /** Удаление у себя убирает сообщение без запросов на сервер. */
    @Test
    fun deleteForMeIsLocalOnly() = runTest(dispatcher) {
        // Дано: сообщение.
        rig.store.insert(sent("s1", "текст"))

        // Когда: удалено у себя.
        rig.service.deleteForMe("s1", CHAT)

        // Тогда: его нет, сервер не вызывался.
        assertTrue(rig.store.messages(CHAT).isEmpty())
        assertTrue(rig.backend.deletes.isEmpty())
    }

    /** Реакция: повтор той же снимает; при отказе сервера возвращается прежняя. */
    @Test
    fun reactionTogglesAndRollsBack() = runTest(dispatcher) {
        // Дано: отправленное сообщение.
        rig.store.insert(sent("s1", "текст"))

        // Когда: поставлена, повторена и снова поставлена.
        rig.service.react("s1", CHAT, "👍")
        assertEquals("👍", rig.store.message(CHAT, "s1")?.reactionMine)
        rig.service.react("s1", CHAT, "👍")
        assertNull(rig.store.message(CHAT, "s1")?.reactionMine)
        rig.backend.actionFailure = BackendError.Network
        rig.service.react("s1", CHAT, "❤️")

        // Тогда: на сервер ушли «👍», снять, «❤️»; последнее откатилось.
        assertEquals(listOf("s1" to "👍", "s1" to null, "s1" to "❤️"), rig.backend.reactions)
        assertNull(rig.store.message(CHAT, "s1")?.reactionMine)
    }

    /** Закреп: на телефоне стоит сразу и остаётся, даже если сервер не принял; открепление убирает. */
    @Test
    fun pinIsLocalFirst() = runTest(dispatcher) {
        // Дано: сообщение и сервер, который не принимает закреп.
        rig.store.insert(sent("s1", "текст"))
        rig.backend.actionFailure = BackendError.Network

        // Когда: закреплено, затем откреплено.
        rig.service.pin("s1", CHAT, pinned = true)
        assertEquals(listOf("s1"), rig.prefs.prefs.value.pinnedMessages[CHAT])
        rig.service.pin("s1", CHAT, pinned = false)

        // Тогда: закрепа нет, на сервер ушли оба запроса.
        assertNull(rig.prefs.prefs.value.pinnedMessages[CHAT])
        assertEquals(listOf("s1" to true, "s1" to false), rig.backend.pins)
    }

    /** Закрепов несколько (C-0056): второй не снимает первый; «Открепить все» снимает каждый на сервере. */
    @Test
    fun severalPinsAndUnpinAll() = runTest(dispatcher) {
        // Дано: два сообщения.
        rig.store.insert(sent("s1", "первое"))
        rig.store.insert(sent("s2", "второе"))

        // Когда: закреплены оба.
        rig.service.pin("s1", CHAT, pinned = true)
        rig.service.pin("s2", CHAT, pinned = true)

        // Тогда: оба в порядке закрепа.
        assertEquals(listOf("s1", "s2"), rig.prefs.prefs.value.pinnedMessages[CHAT])

        // Когда: «Открепить все».
        rig.service.unpinAll(CHAT)

        // Тогда: закрепов нет, на сервер ушло открепление каждого.
        assertNull(rig.prefs.prefs.value.pinnedMessages[CHAT])
        assertEquals(listOf("s1" to true, "s2" to true, "s1" to false, "s2" to false), rig.backend.pins)
    }

    /** Своё отправленное сообщение. */
    private fun sent(id: String, text: String): ChatMessage = sendingMessage(id, text).copy(
        id = id,
        delivery = MessageDelivery.SENT,
    )
}
