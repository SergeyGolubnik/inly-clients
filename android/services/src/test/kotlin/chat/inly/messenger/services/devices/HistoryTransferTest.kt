/*
 * HistoryTransferTest.kt
 * Inly Android · Services · Устройства · тесты
 *
 * Что проверяет: пакет истории C-0042 (protocol/history-package.md) — запись и чтение кадров
 * с файлом вложения, шифр части, ключ меток десктопа (AES-GCM).
 */

package chat.inly.messenger.services.devices

import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.messages.LabelsCipher
import chat.inly.messenger.services.messages.MemoryAttachmentFiles
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Пакет истории. */
class HistoryTransferTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Чаты и файл проходят запись и чтение; неотправленное не переносится; файл ложится в папку получателя. */
    @Test
    fun packageRoundTrip() {
        // Дано: чат с текстом, своим фото и неотправленным; файл фото на телефоне.
        val phoneFiles = MemoryAttachmentFiles(folder.newFolder("phone"))
        val photoName = phoneFiles.write(byteArrayOf(1, 2, 3, 4), "jpg")
        val photo = ChatAttachment(
            kind = AttachmentKind.IMAGE,
            mime = "image/jpeg",
            size = 4,
            localFile = photoName,
            serverId = "a1"
        )
        val chats = mapOf(
            "c1" to listOf(
                ChatMessage(
                    id = "m1",
                    clientId = null,
                    contactId = "c1",
                    outgoing = false,
                    text = "привет",
                    createdAt = 10,
                    readAt = 11
                ),
                ChatMessage(
                    id = "m2",
                    clientId = "k2",
                    contactId = "c1",
                    outgoing = true,
                    createdAt = 12,
                    attachment = photo,
                    reactionPeer = "👍"
                ),
                ChatMessage(
                    id = "k3", clientId = "k3", contactId = "c1", outgoing = true, text = "не ушло", createdAt = 13,
                    delivery = MessageDelivery.FAILED
                ),
            ),
        )
        val file = folder.newFile("plain")
        HistoryPackage.write(file, chats, phoneFiles, now = 100)

        // Когда: десктоп читает пакет.
        val deskFiles = MemoryAttachmentFiles(folder.newFolder("desk"))
        val read = file.inputStream().use { HistoryPackage.read(it, deskFiles) }

        // Тогда: два сообщения, поля на месте, фото — локальным файлом десктопа с теми же байтами.
        val list = read.getValue("c1")
        assertEquals(listOf("m1", "m2"), list.map { it.id })
        assertEquals("привет", list[0].text)
        assertEquals(11L, list[0].readAt)
        assertEquals("👍", list[1].reactionPeer)
        val local = list[1].attachment?.localFile ?: error("нет файла")
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), deskFiles.file(local).readBytes())
        assertNull(list[1].attachment?.serverId)
    }

    /** Часть пакета открывается тем же ключом и не открывается другим. */
    @Test
    fun partCipher() {
        val key = ByteArray(32) { it.toByte() }
        val part = HistoryCrypto.seal(key, "данные".toByteArray())
        assertEquals(12 + "данные".toByteArray().size + 16, part.size)
        assertEquals("данные", HistoryCrypto.open(key, part)?.toString(Charsets.UTF_8))
        assertNull(HistoryCrypto.open(ByteArray(32), part))
    }

    /** Метка с десктопа шифруется ключом меток и открывается на телефоне. */
    @Test
    fun labelsKeyCipher() {
        val key = LabelsCipher.newKey()
        val (iv, ct) = LabelsCipher.sealWith(key, """{"contact_id":"c1","label":"Мама"}""")
        assertEquals("""{"contact_id":"c1","label":"Мама"}""", LabelsCipher.openWith(key, iv, ct))
        assertNull(LabelsCipher.openWith(LabelsCipher.newKey(), iv, ct))
    }

    /** Имена контактов (ERR-0091): кадр `labels` доходит до читателя, id — в нижнем регистре. */
    @Test
    fun labelsFrameRoundTrip() {
        val file = folder.newFile()
        HistoryPackage.write(file, emptyMap(), null, now = 100, labels = mapOf("ABC" to "Мама"))
        val labels = mutableMapOf<String, String>()
        file.inputStream().use { HistoryPackage.read(it, null, labels = labels) }
        assertEquals(mapOf("abc" to "Мама"), labels)
    }
}
