/*
 * MessageSenderTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет отправку: сообщение сразу в ленте «отправляется», затем id сервера; отказы с кодом причины;
 * повтор тем же `client_id`; без сети — сообщения ждут в ленте и уходят повтором по порядку; вложение сначала грузится
 * частями по порядку, потом уходит сообщение; сбой части, неполный файл, пропавший файл и уже загруженный файл.
 * Зачем: повтор без дубля и файл без потерь — суть доставки; ошибка здесь — задвоенное сообщение или «Файл недоступен»
 * (ERR-0265 iOS).
 * Связи: проверяет MessageSenderImpl и AttachmentUploader над MessagesRig.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.AttachmentTransfer
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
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

/** Тесты отправки сообщений. */
@OptIn(ExperimentalCoroutinesApi::class)
class MessageSenderTest {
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

    /** Принятое сообщение получает id сервера, курсор и язык получателя; черновик очищен, событие записано. */
    @Test
    fun sendTextReplacesClientIdWithServerId() = runTest(dispatcher) {
        // Дано: черновик в чате.
        rig.prefs.setDraft(CHAT, "Привет")

        // Когда: отправлен ответ на другое сообщение.
        val failure = rig.service.send("  Привет  ", CHAT, replyTo = "q1")

        // Тогда: на сервер ушёл обрезанный текст с языком, ответом и ключом; сообщение принято и стало «отправлено».
        assertNull(failure)
        // Запрос на сервер.
        val request = rig.backend.sent.single()
        assertEquals("Привет", request.text)
        assertEquals("en", request.language)
        assertEquals("q1", request.replyTo)
        assertEquals(request.clientId, request.clientId.lowercase())
        // Сообщение в истории.
        val message = rig.store.messages(CHAT).single()
        assertEquals("server-${request.clientId}", message.id)
        assertEquals(request.clientId, message.clientId)
        assertEquals(MessageDelivery.SENT, message.delivery)
        assertEquals("en", message.targetLanguage)
        assertTrue(rig.prefs.prefs.value.drafts.isEmpty())
    }

    /** Пустой текст и пробелы не отправляются и не попадают в ленту. */
    @Test
    fun blankTextIsNotSent() = runTest(dispatcher) {
        assertNull(rig.service.send("   ", CHAT))
        assertTrue(rig.backend.sent.isEmpty())
        assertTrue(rig.store.messages(CHAT).isEmpty())
    }

    /** Отказ сервера оставляет сообщение в ленте «не отправлено» с кодом причины. */
    @Test
    fun failureKeepsMessageAsFailedWithCode() = runTest(dispatcher) {
        // Дано: я заблокировал собеседника.
        rig.backend.sendFailure = BackendError.Http(409, BackendErrorCode.PEER_BLOCKED, "x", null)

        // Когда: отправлено сообщение.
        val failure = rig.service.send("Привет", CHAT)

        // Тогда: причина — блок, сообщение «не отправлено» с кодом.
        assertEquals(MessageFailure.PEER_BLOCKED, failure)
        // Сообщение в ленте.
        val message = rig.store.messages(CHAT).single()
        assertEquals(MessageDelivery.FAILED, message.delivery)
        assertEquals("peer_blocked", message.failureCode)
    }

    /** Повтор уходит тем же `client_id` и заканчивается принятым сообщением; принятое повторить нельзя. */
    @Test
    fun retryUsesSameClientIdAndIgnoresDelivered() = runTest(dispatcher) {
        // Дано: сообщение не ушло из-за сети.
        rig.backend.sendFailure = BackendError.Network
        assertEquals(MessageFailure.NETWORK, rig.service.send("Привет", CHAT))
        // Ключ идемпотентности и id сообщения в ленте.
        val key = rig.backend.sent.single().clientId
        val id = rig.store.messages(CHAT).single().id

        // Когда: сеть вернулась, повтор.
        rig.backend.sendFailure = null
        assertNull(rig.service.retry(id, CHAT))

        // Тогда: тот же ключ дважды, сообщение одно, принято.
        assertEquals(listOf(key, key), rig.backend.sent.map { it.clientId })
        assertEquals(MessageDelivery.SENT, rig.store.messages(CHAT).single().delivery)

        // Когда: повтор принятого.
        assertNull(rig.service.retry(rig.store.messages(CHAT).single().id, CHAT))

        // Тогда: на сервер больше ничего не ушло.
        assertEquals(2, rig.backend.sent.size)
    }

    /** Файл грузится частями по порядку, сообщение уходит после него с id вложения; подпись обрезается. */
    @Test
    fun attachmentIsUploadedInPartsThenSent() = runTest(dispatcher) {
        // Дано: файл 10 байт, сервер берёт части по 4.
        val name = rig.files.write(ByteArray(FILE_SIZE) { it.toByte() }, "jpg")
        rig.attachments.partBytes = PART_BYTES

        // Когда: отправлено фото с подписью.
        val failure = rig.service.sendAttachment(photo(name), "  вот  ", CHAT)

        // Тогда: части 4 + 4 + 2 по порядку, весь файл на сервере, сообщение — с id вложения и подписью.
        assertNull(failure)
        assertEquals(listOf(0, 1, 2), rig.attachments.partIndexes)
        assertEquals(listOf(PART_BYTES, PART_BYTES, FILE_SIZE - 2 * PART_BYTES), rig.attachments.partSizes)
        assertEquals(FILE_SIZE, rig.attachments.uploaded.size())
        assertEquals(CHAT, rig.attachments.created.single().contactId)
        // Сообщение на сервере и в истории.
        val request = rig.backend.sent.single()
        assertEquals("slot-1", request.attachmentId)
        assertEquals("вот", request.text)
        // Вложение в истории.
        val stored = checkNotNull(rig.store.messages(CHAT).single().attachment)
        assertEquals("slot-1", stored.serverId)
        assertTrue(stored.available)
        assertEquals(AttachmentTransfer.IDLE, stored.transfer)
    }

    /** Сбой части останавливает загрузку: сообщение не уходит, передача остановлена, причина записана. */
    @Test
    fun partFailureStopsUploadAndMarksFailed() = runTest(dispatcher) {
        // Дано: сервер отказывает на второй части.
        val name = rig.files.write(ByteArray(FILE_SIZE), "jpg")
        rig.attachments.partBytes = PART_BYTES
        rig.attachments.failAtPart = 1

        // Когда: отправлено фото.
        val failure = rig.service.sendAttachment(photo(name), "", CHAT)

        // Тогда: ушла одна часть, сообщение на сервер не отправлено, оно «не отправлено», передача остановлена.
        assertEquals(MessageFailure.NETWORK, failure)
        assertEquals(1, rig.attachments.partSizes.size)
        assertTrue(rig.backend.sent.isEmpty())
        // Сообщение в ленте.
        val message = rig.store.messages(CHAT).single()
        assertEquals(MessageDelivery.FAILED, message.delivery)
        assertEquals(AttachmentTransfer.IDLE, message.attachment?.transfer)
    }

    /** Если сервер не закрыл файл после последней части — «неполно», сообщение не уходит. */
    @Test
    fun incompleteUploadFails() = runTest(dispatcher) {
        // Дано: сервер не считает файл полным.
        val name = rig.files.write(ByteArray(FILE_SIZE), "jpg")
        rig.attachments.completes = false

        // Когда: отправлено фото.
        val failure = rig.service.sendAttachment(photo(name), "", CHAT)

        // Тогда: «неполно».
        assertEquals(MessageFailure.ATTACHMENT_INCOMPLETE, failure)
        assertTrue(rig.backend.sent.isEmpty())
    }

    /** Файл очищен из хранилища — «файла нет», запросов к серверу нет. */
    @Test
    fun missingFileFailsWithoutNetwork() = runTest(dispatcher) {
        // Когда: отправлено вложение, файла которого нет.
        val failure = rig.service.sendAttachment(photo("нет-такого.jpg"), "", CHAT)

        // Тогда: «файла нет», сервер не вызывался.
        assertEquals(MessageFailure.ATTACHMENT_MISSING, failure)
        assertTrue(rig.attachments.created.isEmpty())
        assertTrue(rig.backend.sent.isEmpty())
    }

    /** Уже загруженный файл (повтор после сбоя самого сообщения) второй раз не грузится. */
    @Test
    fun alreadyUploadedFileIsNotUploadedAgain() = runTest(dispatcher) {
        // Дано: файл загружен, сообщение не ушло.
        val name = rig.files.write(ByteArray(FILE_SIZE), "jpg")
        rig.backend.sendFailure = BackendError.Network
        rig.service.sendAttachment(photo(name), "", CHAT)
        // Сколько байт уже на сервере.
        val uploadedOnce = rig.attachments.uploaded.size()
        // Сообщение «не отправлено».
        val id = rig.store.messages(CHAT).single().id

        // Когда: повтор после возвращения сети.
        rig.backend.sendFailure = null
        assertNull(rig.service.retry(id, CHAT))

        // Тогда: файл не грузился повторно, сообщение ушло с прежним id вложения.
        assertEquals(1, rig.attachments.created.size)
        assertEquals(uploadedOnce, rig.attachments.uploaded.size())
        assertEquals("slot-1", rig.backend.sent.last().attachmentId)
    }

    /** С3 (F04) без сети: сообщения ждут в ленте по порядку и уходят повтором по порядку же. */
    @Test
    fun `С3 без сети сообщения ждут и уходят повтором`() = runTest(dispatcher) {
        // Дано: сети нет.
        rig.backend.sendFailure = BackendError.Network

        // Когда: отправлены два сообщения подряд.
        rig.service.send("первое", CHAT)
        rig.clock.seconds += 1
        rig.service.send("второе", CHAT)

        // Тогда: оба в ленте по порядку и оба «не отправлено».
        assertEquals(listOf("первое", "второе"), rig.store.messages(CHAT).map { it.text })
        assertTrue(rig.store.messages(CHAT).all { it.delivery == MessageDelivery.FAILED })
        // Сколько попыток было без сети.
        val attempts = rig.backend.sent.size

        // Когда: сеть вернулась и повторены по порядку.
        rig.backend.sendFailure = null
        rig.store.messages(CHAT).forEach { rig.service.retry(it.id, CHAT) }

        // Тогда: повтор ушёл по порядку, оба приняты.
        assertEquals(listOf("первое", "второе"), rig.backend.sent.drop(attempts).map { it.text })
        assertTrue(rig.store.messages(CHAT).all { it.delivery == MessageDelivery.SENT })
    }

    /** Фото в папке вложений. */
    private fun photo(name: String): ChatAttachment =
        ChatAttachment(
            kind = AttachmentKind.IMAGE,
            mime = "image/jpeg",
            size = FILE_SIZE.toLong(),
            width = 4,
            height = 3,
            localFile = name,
        )

    /** Значения тестов. */
    private companion object {
        /** Размер файла, байт. */
        const val FILE_SIZE = 10

        /** Размер части, байт. */
        const val PART_BYTES = 4
    }

    /** Группа (C-0052): упоминания сдвигаются на обрезку, автор ответа — в открытом списке; в личном — их нет. */
    @Test
    fun groupMentionsShiftAndIncludeReplyAuthor() = runTest(dispatcher) {
        val group = "g:11111111-1111-1111-1111-111111111111"
        rig.store.edit(group) {
            it + ChatMessage(
                id = "q1",
                clientId = null,
                contactId = group,
                outgoing = false,
                text = "Вопрос",
                createdAt = 1,
                senderMemberId = "m-vera",
            )
        }

        rig.service.send("  @Боря, глянь", group, replyTo = "q1", mentions = listOf(ChatMention("m-bob", 2, 5)))
        rig.service.send("@Боря", CHAT, mentions = listOf(ChatMention("m-bob", 0, 5)))

        val request = rig.backend.sent.first()
        assertEquals(listOf(ChatMention("m-bob", 0, 5)), request.mentions)
        assertEquals(listOf("m-bob", "m-vera"), request.mentionIds)
        assertEquals(listOf(ChatMention("m-bob", 0, 5)), rig.store.messages(group).last().mentions)
        assertTrue(rig.backend.sent.last().mentions.isEmpty())
        assertTrue(rig.backend.sent.last().mentionIds.isEmpty())
    }

    /** Превью ссылки (C-0053): годное уходит без картинки у текста, с картинкой — у вложения; без ссылки — нет. */
    @Test
    fun linkPreviewGoesWithMessageOnlyWhenTextHasLink() = runTest(dispatcher) {
        val preview = LinkPreview("https://example.org/a", "Заголовок", image = true)

        rig.service.send("смотри https://example.org/a", CHAT, linkPreview = preview)
        rig.service.send("ссылку стёр", CHAT, linkPreview = preview)

        assertEquals(preview.copy(image = false), rig.backend.sent[0].linkPreview)
        assertNull(rig.backend.sent[1].linkPreview)
        assertEquals(preview.copy(image = false), rig.store.messages(CHAT).first().linkPreview)
    }
}
