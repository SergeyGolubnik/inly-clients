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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Base64

/** Пакет истории. */
class HistoryTransferTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Чаты и файл проходят запись и чтение; неотправленное не переносится; файл ложится в папку получателя. */

    /** Превью ссылки (C-0053) переносится полем `link_preview` вместе с признаком картинки. */
    @Test
    fun linkPreviewSurvivesPackage() {
        val preview = chat.inly.messenger.models.messages.LinkPreview(
            url = "https://example.org/a",
            title = "T",
            description = "D",
            site = "S",
            image = true,
        )
        val message = ChatMessage(
            id = "m1",
            clientId = null,
            contactId = "c1",
            outgoing = false,
            text = "https://example.org/a",
            createdAt = 1,
            linkPreview = preview,
        )
        val json = kotlinx.serialization.json.Json { explicitNulls = false }
        val encoded = json.encodeToString(HistoryMessage.serializer(), HistoryMessage.of(message))
        assertEquals(true, encoded.contains("\"link_preview\":{\"u\":\"https://example.org/a\""))
        assertEquals(preview, json.decodeFromString(HistoryMessage.serializer(), encoded).toModel("c1")?.linkPreview)
    }

    /** Кружок (C-0054) переносится признаком `video_note` у вложения; у обычного видео поля нет. */
    @Test
    fun videoNoteSurvivesPackage() {
        val note = ChatAttachment(
            kind = AttachmentKind.VIDEO,
            mime = "video/mp4",
            size = 9,
            width = 400,
            height = 400,
            videoNote = true,
        )
        val message = ChatMessage(
            id = "m1",
            clientId = null,
            contactId = "c1",
            outgoing = true,
            text = null,
            createdAt = 1,
            attachment = note,
        )
        val json = kotlinx.serialization.json.Json { explicitNulls = false }
        val encoded = json.encodeToString(HistoryMessage.serializer(), HistoryMessage.of(message))
        assertEquals(true, encoded.contains("\"video_note\":true"))
        val decoded = json.decodeFromString(HistoryMessage.serializer(), encoded).toModel("c1")
        assertEquals(true, decoded?.attachment?.videoNote)
        val video = message.copy(attachment = note.copy(videoNote = false))
        val plain = json.encodeToString(HistoryMessage.serializer(), HistoryMessage.of(video))
        assertEquals(false, plain.contains("video_note"))
    }

    /** Свой стикер (C-0126) переносится эмодзи `sticker_emoji`; у чужого типа картинки признак не берётся. */
    @Test
    fun ownStickerSurvivesPackage() {
        val sticker = ChatAttachment(AttachmentKind.IMAGE, "image/png", 9, width = 512, height = 512)
            .copy(stickerEmoji = "😎")
        val json = kotlinx.serialization.json.Json { explicitNulls = false }
        fun moved(attachment: ChatAttachment): String? {
            val message = ChatMessage(
                id = "m1",
                clientId = null,
                contactId = "c1",
                outgoing = true,
                text = null,
                createdAt = 1,
                attachment = attachment,
            )
            val encoded = json.encodeToString(HistoryMessage.serializer(), HistoryMessage.of(message))
            return json.decodeFromString(HistoryMessage.serializer(), encoded).toModel("c1")?.attachment?.stickerEmoji
        }
        assertEquals("😎", moved(sticker))
        assertEquals(null, moved(sticker.copy(mime = "image/jpeg")))
    }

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

    /**
     * Исчезающие (C-0068): истёкшие не пишутся, срок и строка таймера переносятся, у кадра чата — таймер; строка
     * таймера группы — локальная, в пакет не идёт; истёкшее за время переноса читатель отбрасывает.
     */
    @Test
    fun disappearingRoundTrip() {
        fun msg(id: String, contactId: String = "c1", createdAt: Long = 10) =
            ChatMessage(
                id = id,
                clientId = null,
                contactId = contactId,
                outgoing = false,
                text = id,
                createdAt = createdAt,
            )
        val chats = mapOf(
            "c1" to listOf(
                msg("gone").copy(disappearS = 50, expiresAt = 60),
                msg("timer").copy(text = null, disappearSet = 86_400),
                msg("lives").copy(disappearS = 86_400, expiresAt = 200),
                msg("soon").copy(disappearS = 100, expiresAt = 150),
            ),
            "g:g1" to listOf(msg("gline", "g:g1").copy(text = null, disappearSet = 604_800)),
        )
        val file = folder.newFile("plain")
        HistoryPackage.write(file, chats, null, now = 100)
        val header = file.readBytes().toString(Charsets.ISO_8859_1)
        assertTrue(header.contains("\"disappear_s\":86400"))

        val read = file.inputStream().use { HistoryPackage.read(it, null, now = 160) }
        val list = read.getValue("c1")
        assertEquals(listOf("timer", "lives"), list.map { it.id })
        assertEquals(86_400, list[0].disappearSet)
        assertEquals(200L, list[1].expiresAt)
        assertNull(read["g:g1"])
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

    /** Своё имя (ERR-0101): кадр `profile` доходит до читателя; без имени кадра нет. */
    @Test
    fun profileFrameRoundTrip() {
        val file = folder.newFile()
        HistoryPackage.write(file, emptyMap(), null, now = 100, profileName = "Anya")
        val profile = StringBuilder()
        file.inputStream().use { HistoryPackage.read(it, null, profile = profile) }
        assertEquals("Anya", profile.toString())
        val empty = folder.newFile()
        HistoryPackage.write(empty, emptyMap(), null, now = 100)
        val none = StringBuilder()
        empty.inputStream().use { HistoryPackage.read(it, null, profile = none) }
        assertEquals("", none.toString())
    }

    /** Правило имён (ERR-0091, F23 С7): своя метка не затирается, пустая — заменяется, пустое входящее — мимо. */
    @Test
    fun missingKeepsOwnLabels() {
        val own = mapOf("c1" to "Своя метка", "c2" to "")
        val incoming = mapOf("c1" to "Мама", "c2" to "Папа", "c3" to "")
        assertEquals(mapOf("c2" to "Папа"), ContactNames.missing(own, incoming))
    }

    /** Векторы Android ↔ iOS (F23 С1): пакет читается одинаково. */
    @Test
    fun crossPlatformVectors() {
        // Генерация: пишем свой файл вектора и дальше не читаем — чужие могут быть ещё не созданы.
        if (System.getenv("INLY_WRITE_VECTORS") == "1") {
            val plain = folder.newFile("package-android")
            F23Vectors.writePackage(plain)
            F23Vectors.write("package-android.b64", plain.readBytes())
            return
        }
        for (name in listOf("package-android.b64", "package-ios.b64")) {
            val refs = mutableListOf<FileRef>()
            val labels = mutableMapOf<String, String>()
            val chats = ByteArrayInputStream(F23Vectors.bytes(name)).use {
                HistoryPackage.read(it, null, refs = refs, labels = labels)
            }
            val list = chats.getValue("c1")
            assertEquals(name, listOf("m1", "m2", "m3"), list.map { it.id })
            assertEquals(name, true, list[0].outgoing)
            assertEquals(name, "привет", list[0].text)
            assertEquals(name, 100L, list[0].createdAt)
            assertEquals(name, false, list[1].outgoing)
            assertEquals(name, "ответ", list[1].text)
            assertEquals(name, "m1", list[1].replyTo)
            assertEquals(name, 150L, list[1].editedAt)
            assertEquals(name, "👍", list[1].reactionMine)
            assertEquals(name, true, list[2].outgoing)
            val attachment = list[2].attachment ?: error("$name: у m3 нет вложения")
            assertEquals(name, AttachmentKind.IMAGE, attachment.kind)
            assertEquals(name, "image/jpeg", attachment.mime)
            assertEquals(name, 4L, attachment.size)
            assertNull(name, attachment.localFile)
            assertEquals(name, listOf(F23Vectors.REF), refs)
            assertEquals(name, F23Vectors.LABELS, labels)
            val group = chats.getValue(F23Vectors.GROUP_CHAT).single()
            assertEquals(name, "всем", group.text)
            assertEquals(name, "u2", group.senderMemberId)
            assertEquals(name, "Боря", group.senderName)
            assertEquals(name, mapOf("u1" to "❤️", "u2" to "👍"), group.memberReactions)
        }
    }
}

/**
 * Общие данные векторов между платформами (F23 С1): одни и те же на Android и iOS,
 * см. `protocol/vectors/history/README.md`. Тест пишет свои файлы только при `INLY_WRITE_VECTORS=1`;
 * без переменной читает оба набора и сверяет.
 */
internal object F23Vectors {
    /** Время пакета и копии, unix-с. */
    const val CREATED_AT = 1_764_800_000L

    /** Энтропия фразы E — 16 байт `0x11`. */
    val PHRASE_ENTROPY = ByteArray(16) { 0x11 }

    /** Ключ копии MBK — 32 байта `0x22`. */
    val MBK = ByteArray(32) { 0x22 }

    /** Чужая энтропия фразы — 16 байт `0x12`. */
    val FOREIGN_ENTROPY = ByteArray(16) { 0x12 }

    /** id телефона копии. */
    const val DEVICE_ID = "vec-device"

    /** Ссылка на вложение копии в облаке (кадр `file_ref`). */
    val REF = FileRef(contactId = "c1", messageId = "m3", objectName = "abc", key = "k", size = 4)

    /** Чат группы вектора (C-0051): ключ `g:<id>`. */
    const val GROUP_CHAT = "g:g1"

    /** Имена контактов (кадр `labels`). */
    val LABELS = mapOf("c1" to "Мама")

    /** Чаты вектора: m1 своё «привет», m2 чужой ответ с реакцией, m3 своё фото без файла. */
    fun chats(): Map<String, List<ChatMessage>> = mapOf(
        "c1" to listOf(
            ChatMessage(
                id = "m1",
                clientId = null,
                contactId = "c1",
                outgoing = true,
                text = "привет",
                createdAt = 100,
            ),
            ChatMessage(
                id = "m2",
                clientId = null,
                contactId = "c1",
                outgoing = false,
                text = "ответ",
                replyTo = "m1",
                createdAt = 110,
                editedAt = 150,
                reactionMine = "👍",
            ),
            ChatMessage(
                id = "m3",
                clientId = null,
                contactId = "c1",
                outgoing = true,
                createdAt = 120,
                attachment = ChatAttachment(kind = AttachmentKind.IMAGE, mime = "image/jpeg", size = 4),
            ),
        ),
        GROUP_CHAT to listOf(
            ChatMessage(
                id = "m4",
                clientId = null,
                contactId = GROUP_CHAT,
                outgoing = false,
                text = "всем",
                createdAt = 130,
                senderMemberId = "u2",
                senderName = "Боря",
                memberReactions = mapOf("u1" to "❤️", "u2" to "👍"),
            ),
        ),
    )

    /** Записать открытый текст пакета вектора в [file] — он же открытый текст копии. */
    fun writePackage(file: File) {
        HistoryPackage.write(file, chats(), null, now = CREATED_AT, refs = listOf(REF), labels = LABELS)
    }

    /** Папка `protocol/vectors/history`: от папки модуля вверх до корня репозитория. */
    fun directory(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "protocol/history-package.md").isFile) return File(dir, "protocol/vectors/history")
            dir = dir.parentFile
        }
        error("не найден корень репозитория с protocol/vectors/history")
    }

    /** Байты файла вектора [name]. */
    fun bytes(name: String): ByteArray =
        Base64.getDecoder().decode(File(directory(), name).readText().trim())

    /** Записать файл вектора [name] — base64 одной строкой. */
    fun write(name: String, bytes: ByteArray) {
        val dir = directory().apply { mkdirs() }
        File(dir, name).writeText(Base64.getEncoder().encodeToString(bytes) + "\n")
    }
}
