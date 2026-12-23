/*
 * CalendarSyncTest.kt
 * Inly Android · Services · Тесты
 *
 * Что делает: проверяет очередь, хранение, перенос и напоминания календаря группы.
 * Зачем: событие не должно потеряться без сети, после перезапуска или на новом устройстве.
 * Связи: MessagesRig, MessagesStore, HistoryMessage, StoredChatPreferences.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.calendar.BirthDate
import chat.inly.messenger.models.calendar.CalendarChange
import chat.inly.messenger.models.calendar.GroupCalendar
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessagesTuning
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.devices.HistoryMessage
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

/** Календарь на тестовой истории и транспорте. */
class CalendarSyncTest {
    /** Изолированные файлы стенда. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Общий тестовый диспетчер очереди и синхронизации. */
    private val dispatcher = StandardTestDispatcher()

    /** Сервис и хранилище с управляемыми ответами сервера. */
    private val rig by lazy { MessagesRig(folder.root, dispatcher) }

    /** Ключ семейного чата. */
    private val group = GroupChat.key("g1")

    /** День рождения с годом. */
    private val birthday = CalendarChange.birthday("Аня", BirthDate(2, 29, 2000))

    /** Обычное событие. */
    private val dinner = CalendarChange.event("Ужин", 1_798_128_000)

    /** Завершаем фоновые задачи стенда. */
    @After
    fun stop() = rig.close()

    /** Полученная строка истории с действием [change]. */
    private fun row(change: CalendarChange) =
        ChatMessage(change.op, null, group, false, createdAt = 1, cal = change)

    /** После сбоя сети очередь переживает перезапуск, повтор использует прежний ключ. */
    @Test
    fun queueAndHistory() = runTest(dispatcher) {
        rig.backend.sendFailure = BackendError.Network
        assertEquals(MessageFailure.NETWORK, rig.service.changeCalendar(group, birthday))
        // Событие видно сразу и целиком переживает строку базы.
        val pending = rig.store.messages(group).single()
        assertTrue(GroupCalendar.from(listOf(pending)).pending)
        assertEquals(birthday, MessageRow.of(StoredMessage.of(pending)).toStored().toModel().cal)
        // Читаем ту же историю при следующем запуске.
        val restarted = MessagesStore(rig.history, rig.files, rig.scope, io = Dispatchers.Unconfined)
        assertEquals(birthday, restarted.messages(group).single().cal)
        rig.backend.sendFailure = null
        rig.sender.resendPending()
        // Повтор остаётся тихой операцией без таймера чата.
        val sent = rig.backend.sent.last()
        assertEquals(pending.clientId, sent.clientId)
        assertEquals(birthday, sent.cal)
        assertTrue(sent.silent)
        assertNull(sent.disappearS)
        assertFalse(GroupCalendar.from(rig.store.messages(group)).pending)
    }

    /** Входящее и копия своего с компьютера подтверждаются без пузырей и непрочитанных. */
    @Test
    fun incomingStaysOutOfFeed() = runTest(dispatcher) {
        // Чужая операция и копия своей со второго устройства.
        val incoming = incomingItem("m1", 1).copy(contactId = group, text = null, cal = dinner)
        val linked = incoming.copy(id = "m2", seq = 2, outgoing = true, cal = birthday)
        rig.backend.pages += MessageFeedPage(listOf(incoming, linked), 2, false)
        rig.service.sync()
        // В истории есть обе, в переписке их нет.
        val rows = rig.store.messages(group)
        assertEquals(2, GroupCalendar.from(rows).events.size)
        assertTrue(rows.all { it.isUnsent && !it.isScheduled && !it.isUnread && it.text == null })
        assertEquals(setOf("m1", "m2"), rig.backend.acks.flatMap { it.ids }.toSet())
    }

    /** Подтверждённое удаление вытесняет прежние правки и не воскресает после переноса. */
    @Test
    fun removalAndLimits() {
        // Событие удалено раньше, чем пришла копия создания.
        val event = GroupCalendar.from(listOf(row(dinner))).events.single()
        val remove = row(event.remove())
        rig.store.importHistory(mapOf(group to listOf(row(dinner), remove)))
        rig.store.importHistory(mapOf(group to listOf(row(dinner))))
        assertEquals(listOf(remove), rig.store.messages(group))
        // Переполненный чат не вытесняет события.
        val history = List(MessagesTuning.MAX_MESSAGES_PER_CHAT + 1) {
            ChatMessage("m$it", null, group, false, createdAt = it.toLong(), text = "Hello")
        }
        rig.store.edit(group) { listOf(row(birthday)) + history }
        assertEquals(birthday, rig.store.messages(group).first().cal)
        assertEquals(history.size, rig.store.messages(group).size)
        // Очистка истории на устройстве убирает и события.
        rig.store.clear(group)
        assertTrue(GroupCalendar.from(rig.store.messages(group)).events.isEmpty())
    }

    /** Пакет истории переносит обе формы даты, испорченное и личное не принимает. */
    @Test
    fun historyPackage() {
        for (change in listOf(birthday, dinner)) {
            // Запись пакета для этой строки.
            val packed = HistoryMessage.of(row(change))
            assertEquals(change, packed.toModel(group)?.cal)
            assertNull(packed.toModel(CHAT))
            assertNull(packed.copy(cal = packed.cal?.copy(rev = 0)).toModel(group))
        }
    }

    /** В личный чат и с ошибкой формы ничего не отправляется. */
    @Test
    fun invalid() = runTest(dispatcher) {
        assertEquals(MessageFailure.REJECTED, rig.service.changeCalendar(CHAT, dinner))
        assertEquals(MessageFailure.REJECTED, rig.service.changeCalendar(group, dinner.copy(rev = 0)))
        assertTrue(rig.backend.sent.isEmpty())
    }
}
