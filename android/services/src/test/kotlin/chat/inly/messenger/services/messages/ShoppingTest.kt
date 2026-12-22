/*
 * ShoppingTest.kt
 * Inly Android · Services · Тесты
 *
 * Что делает: проверяет слияние, локальную очередь и хранение покупок.
 * Зачем: повтор после потери сети и порядок ленты не должны менять итог.
 * Связи: MessagesRig, MessagesStore, ShoppingList, MessageRow.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.ShoppingChange
import chat.inly.messenger.models.messages.ShoppingList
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

/** Проверки списка покупок на тестовой истории и транспорте. */
class ShoppingTest {
    /** Изолированные файлы стенда. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Общий тестовый диспетчер очереди и синхронизации. */
    private val dispatcher = StandardTestDispatcher()

    /** Сервис и хранилище с управляемыми ответами сервера. */
    private val rig by lazy { MessagesRig(folder.root, dispatcher) }

    /** Ключ семейного чата. */
    private val group = GroupChat.key("g1")

    /** Первая покупка с пробелами по краям названия. */
    private val milk = ShoppingChange.add(" Milk ")

    /** Завершаем фоновые задачи стенда. */
    @After
    fun stop() = rig.close()

    /** Полученная строка истории с действием [change]. */
    private fun row(change: ShoppingChange) =
        ChatMessage(change.op, null, group, false, createdAt = 1, shop = change)

    /** Параллельные изменения сходятся, а повторный импорт не возвращает удалённое. */
    @Test
    fun concurrentFieldsAndDelete() {
        // Участники видят одну исходную позицию.
        val first = row(milk)
        val item = ShoppingList.from(listOf(first)).items.single()
        // Пока один уточняет количество, второй отмечает товар купленным.
        val rename = row(item.rename("Milk 2 L"))
        val bought = row(item.check(true))
        // Доставка повторяет отметку и меняет порядок.
        val messages = listOf(first, rename, bought, bought)
        val result = ShoppingList.from(messages)
        assertEquals(result, ShoppingList.from(messages.reversed()))
        assertEquals(item.copy(name = "Milk 2 L", bought = true, rev = 2), result.items.single())
        assertTrue(ShoppingList.from(listOf(bought, rename)).items.isEmpty())
        // Две одновременные правки одного поля тоже должны дать общий итог.
        val other = row(item.rename("Milk 3 L"))
        assertEquals(ShoppingList.from(messages + other), ShoppingList.from(listOf(other) + messages))
        // Удаление получено раньше исходной позиции.
        val remove = row(item.remove())
        rig.store.importHistory(mapOf(group to listOf(remove) + messages))
        rig.store.importHistory(mapOf(group to messages))
        assertEquals(listOf(remove), rig.store.messages(group))
        assertTrue(ShoppingList.from(rig.store.messages(group)).items.isEmpty())
    }

    /** После сбоя сети очередь переживает перезапуск, повтор использует прежний ключ. */
    @Test
    fun queueAndHistory() = runTest(dispatcher) {
        rig.backend.sendFailure = BackendError.Network
        assertEquals(MessageFailure.NETWORK, rig.service.changeShopping(group, milk))
        // До восстановления связи позиция видна и уже хранится в локальной очереди.
        val pending = rig.store.messages(group).single()
        assertTrue(ShoppingList.from(listOf(pending)).pending)
        assertEquals(milk, MessageRow.of(StoredMessage.of(pending)).toStored().toModel().shop)
        // Читаем ту же историю при следующем запуске.
        val restarted = MessagesStore(rig.history, rig.files, rig.scope, io = Dispatchers.Unconfined)
        val recovered = restarted.messages(group).single()
        assertEquals(milk, recovered.shop)
        assertEquals("network", recovered.failureCode)
        rig.backend.sendFailure = null
        rig.sender.resendPending()
        // Повтор должен остаться тихой операцией, без таймера чата.
        val sent = rig.backend.sent.last()
        assertEquals(recovered.clientId, sent.clientId)
        assertTrue(sent.silent)
        assertNull(sent.disappearS)
        assertFalse(ShoppingList.from(rig.store.messages(group)).pending)
        assertEquals(1, rig.store.messages(group).size)
    }

    /** Изменения от участника и своего десктопа подтверждаются без пузырей в ленте. */
    @Test
    fun mirroredAndIncoming() = runTest(dispatcher) {
        // В одной странице приходят входящая операция и копия своей со второго устройства.
        val incoming = incomingItem("m1", 1).copy(contactId = group, text = null, shop = milk)
        val linked = incoming.copy(id = "m2", seq = 2, outgoing = true, shop = ShoppingChange.add("Tea"))
        rig.backend.pages += MessageFeedPage(listOf(incoming, linked), 2, false)
        rig.service.sync()
        // В истории видны обе операции, в переписке их нет.
        val rows = rig.store.messages(group)
        assertEquals(2, ShoppingList.from(rows).items.size)
        assertTrue(rows.all { it.isUnsent && !it.isScheduled && !it.isUnread && it.text == null })
        assertEquals(setOf("m1", "m2"), rig.backend.acks.flatMap { it.ids }.toSet())
    }

    /** Ограничение истории чата не вытесняет покупки. */
    @Test
    fun busyChatKeepsShoppingOutsideMessageLimit() {
        // Чат уже заполнен до предела обычных сообщений.
        val history = List(chat.inly.messenger.models.messages.MessagesTuning.MAX_MESSAGES_PER_CHAT) {
            ChatMessage("m$it", null, group, false, createdAt = it.toLong(), text = "Hello")
        }
        rig.store.edit(group) { listOf(row(milk)) + history }
        rig.store.insert(history.last().copy(id = "last"))
        // Вытеснено самое старое обычное сообщение, покупка сохранена.
        val rows = rig.store.messages(group)
        assertEquals(milk, rows.first().shop)
        assertEquals(history.size + 1, rows.size)
        assertEquals("m1", rows[1].id)
    }

    /** Проверяем форму операции и отказ отправлять её в личный чат. */
    @Test
    fun invalid() = runTest(dispatcher) {
        assertFalse(milk.copy(id = "x").valid)
        assertFalse(milk.copy(rev = 0).valid)
        assertFalse(milk.copy(name = null, bought = false).valid)
        assertFalse(milk.copy(removed = true).valid)
        assertFalse(milk.copy(name = " ").valid)
        assertFalse(milk.copy(name = "🍎".repeat(61)).valid)
        assertEquals(MessageFailure.REJECTED, rig.service.changeShopping(CHAT, milk))
        assertTrue(rig.backend.sent.isEmpty())
    }
}
