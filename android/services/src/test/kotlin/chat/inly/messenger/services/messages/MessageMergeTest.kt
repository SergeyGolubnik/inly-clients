/*
 * MessageMergeTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет слияние записи ленты с сообщением на телефоне: id вместо `client_id`, доставлено и прочитано,
 * изменённый текст, удалённое у всех, реакции и вложение сервера.
 * Зачем: лента приходит изменениями, а тело своего сообщения сервер не возвращает — ошибка слияния теряет текст.
 * Связи: проверяет MessageMerge.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.MessageDelivery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты слияния ленты. */
class MessageMergeTest {
    /** Своё сообщение получает id сервера и курсор, но сохраняет текст и время телефона. */
    @Test
    fun outgoingKeepsTextAndGetsServerId() {
        // Дано: своё сообщение отправляется, лента вернула его без текста.
        val local = sendingMessage("client-1", "Привет", createdAt = 100)
        val item = outgoingItem("server-1", "client-1", seq = 7, deliveredAt = 120).copy(createdAt = 105)

        // Когда: запись слита с сообщением.
        val merged = local.merged(item)

        // Тогда: id и курсор сервера, текст и время телефона, принято и доставлено.
        assertEquals("server-1", merged.id)
        assertEquals("client-1", merged.clientId)
        assertEquals(7L, merged.seq)
        assertEquals("Привет", merged.text)
        assertEquals(100L, merged.createdAt)
        assertEquals(MessageDelivery.SENT, merged.delivery)
        assertEquals(120L, merged.deliveredAt)
    }

    /** Чужое сообщение приходит с телом; новая запись с изменённым текстом заменяет прежний. */
    @Test
    fun editedIncomingTakesNewText() {
        // Дано: чужое сообщение с прежним текстом.
        val first = newMessage(incomingItem("m1", seq = 1, text = "Привет"), CHAT)

        // Когда: сервер прислал правку.
        val merged = first.merged(incomingItem("m1", seq = 2, text = "Привет!").copy(editedAt = 50))

        // Тогда: новый текст, время правки известно.
        assertEquals("Привет!", merged.text)
        assertEquals("Привет!", merged.displayText)
        assertEquals(50L, merged.editedAt)
    }

    /** Квитанция с тем же текстом не трогает тело и отмечает доставку. */
    @Test
    fun deliveryWithSameTextKeepsBody() {
        // Дано: чужое сообщение с текстом.
        val message = newMessage(incomingItem("m1", seq = 1, text = "Привет"), CHAT)

        // Когда: пришла квитанция с тем же текстом.
        val merged = message.merged(incomingItem("m1", seq = 2, text = "Привет").copy(deliveredAt = 9))

        // Тогда: текст на месте, квитанция учтена.
        assertEquals("Привет", merged.text)
        assertEquals(9L, merged.deliveredAt)
    }

    /** Удалённое у всех теряет текст и вложение. */
    @Test
    fun deletedForEveryoneLosesBody() {
        // Дано: чужое сообщение с фото.
        val message = newMessage(incomingItem("m1", seq = 1).copy(attachment = photo()), CHAT)

        // Когда: сервер прислал «удалено».
        val merged = message.merged(incomingItem("m1", seq = 2, text = null).copy(deleted = true))

        // Тогда: тела нет.
        assertTrue(merged.deleted)
        assertNull(merged.text)
        assertNull(merged.attachment)
        assertNull(merged.displayText)
    }

    /** Реакции — как прислал сервер, в том числе снятые. */
    @Test
    fun reactionsFollowServer() {
        // Дано: сообщение с моей реакцией.
        val message = newMessage(incomingItem("m1", seq = 1), CHAT).copy(reactionMine = "👍")

        // Когда: сервер прислал реакцию собеседника и снял мою.
        val merged = message.merged(incomingItem("m1", seq = 2).copy(reactionMine = null, reactionPeer = "❤️"))

        // Тогда: мои нет, собеседника есть.
        assertNull(merged.reactionMine)
        assertEquals("❤️", merged.reactionPeer)
    }

    /** Вложение: данные сервера дополняют файл на телефоне, файл не теряется. */
    @Test
    fun attachmentKeepsLocalFileAndTakesServerState() {
        // Дано: своё фото уже лежит в папке, на сервере ещё не отмечено.
        val local = sendingMessage("c1", "подпись")
            .copy(attachment = photo(serverId = "x", available = false).copy(localFile = "f1.jpg"))

        // Когда: лента вернула вложение, лежащее на сервере.
        val merged = local.merged(outgoingItem("s1", "c1", seq = 3).copy(attachment = photo(serverId = "att-9")))

        // Тогда: файл телефона на месте, id и «лежит» — с сервера.
        val attachment = checkNotNull(merged.attachment)
        assertEquals("f1.jpg", attachment.localFile)
        assertEquals("att-9", attachment.serverId)
        assertTrue(attachment.available)
    }

    /** Новое чужое сообщение: текст с сервера, непрочитанное. */
    @Test
    fun newIncomingTakesServerText() {
        // Дано: запись ленты с текстом.
        val item = incomingItem("m1", seq = 1, text = "Привет")

        // Когда: создано сообщение.
        val message = newMessage(item, CHAT)

        // Тогда: текст с сервера, непрочитанное чужое.
        assertEquals("Привет", message.displayText)
        assertTrue(message.isUnread)
        assertFalse(message.outgoing)
    }

    /** ERR-0077: повтор уже расшифрованного после квитанции (конверт стёрт) — заглушка не затирает текст. */
    @Test
    fun placeholderRepeatKeepsDecryptedText() {
        val message = newMessage(incomingItem("m1", seq = 1, text = "Привет"), CHAT)
        val stub = chat.inly.messenger.services.e2e.SealedMessagesBackend.unreadable()
        val repeat = incomingItem("m1", seq = 1, text = stub)
        assertEquals("Привет", message.merged(repeat).text)
    }

    /** C-0064: была заглушка, пришёл переотправленный конверт — текст и настоящее вложение вместо заглушки. */
    @Test
    fun resealedReplacesPlaceholder() {
        val stub = chat.inly.messenger.services.e2e.SealedMessagesBackend.unreadable()
        val sealedFile = photo().copy(mime = "application/octet-stream", available = false)
        val message = newMessage(incomingItem("m1", seq = 1, text = stub).copy(attachment = sealedFile), CHAT)
        val real = photo().copy(mime = "image/jpeg", available = true)
        val healed = message.merged(incomingItem("m1", seq = 5, text = "подпись").copy(attachment = real))
        assertEquals("подпись", healed.text)
        assertEquals("image/jpeg", healed.attachment?.mime)
        assertTrue(healed.attachment?.available == true)
    }
}
