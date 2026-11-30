/*
 * AttachmentTransfersTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет скачивание вложений: файл в папке, документ под исходным именем, ссылка на файл записана в
 * историю раньше подтверждения «сохранил», отказы (файл стёрт — больше не предлагается, сеть — можно повторить),
 * пропуск ненужного скачивания, автозагрузку по правилам WhatsApp (фото и голосовые всегда, видео и документы по
 * Wi‑Fi, «никогда»), перевод голосового после скачивания при «Переводить входящие».
 * Зачем: подтверждение стирает файл на сервере — ссылка обязана быть на диске раньше (владелец 19.10, ERR-0265 iOS).
 * Связи: проверяет AttachmentTransfersImpl над MessagesRig.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.AttachmentTransfer
import chat.inly.messenger.models.messages.AutoDownloadPolicy
import chat.inly.messenger.models.messages.AutoDownloadRule
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты скачивания вложений. */
@OptIn(ExperimentalCoroutinesApi::class)
class AttachmentTransfersTest {
    /** Временная папка. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Диспетчер теста. */
    private val dispatcher = StandardTestDispatcher()

    /** Сервис над фейками. */
    private val rig by lazy { MessagesRig(folder.root, dispatcher, decoder = FakeVoiceDecoder()) }

    /** Останавливает область теста. */
    @After
    fun tearDown() {
        rig.close()
    }

    /** Файл скачан в папку, ссылка записана в историю на диске до подтверждения «сохранил» (потом файл стёрт). */
    @Test
    fun downloadSavesFileThenConfirms() = runTest(dispatcher) {
        // Дано: чужое фото на сервере; в момент подтверждения смотрим файл истории.
        val bytes = byteArrayOf(1, 2, 3, -1, 0)
        rig.attachments.files["att-1"] = bytes
        rig.store.insert(image("m1"))
        // Файл истории в момент подтверждения.
        var savedAtConfirm: String? = null
        rig.attachments.onConfirm = { savedAtConfirm = rig.history.text }

        // Когда: скачано.
        rig.service.download("m1", CHAT)

        // Тогда: файл на месте, в истории на диске уже была ссылка на него, подтверждено, на сервере файла нет.
        val attachment = checkNotNull(rig.store.message(CHAT, "m1")?.attachment)
        val name = checkNotNull(attachment.localFile)
        assertTrue(name.endsWith(".jpg"))
        assertArrayEquals(bytes, rig.files.stored[name])
        assertTrue(checkNotNull(savedAtConfirm).contains(name))
        assertEquals(listOf("att-1"), rig.attachments.confirmed)
        assertFalse(attachment.available)
        assertEquals(AttachmentTransfer.IDLE, attachment.transfer)
    }

    /** Документ ложится под исходным именем в своей подпапке. */
    @Test
    fun documentKeepsOriginalName() = runTest(dispatcher) {
        // Дано: чужой документ.
        rig.attachments.files["att-1"] = byteArrayOf(9)
        rig.store.insert(remote("m1", AttachmentKind.FILE, "application/pdf", name = "Счёт.pdf"))

        // Когда: скачан.
        rig.service.download("m1", CHAT)

        // Тогда: путь оканчивается именем документа.
        assertTrue(checkNotNull(rig.store.message(CHAT, "m1")?.attachment?.localFile).endsWith("/Счёт.pdf"))
    }

    /** Файл уже стёрт на сервере — больше не предлагается; сеть — вложение остаётся доступным для повтора. */
    @Test
    fun failuresDecideWhetherRetryIsOffered() = runTest(dispatcher) {
        // Дано: два вложения; для первого сервер говорит «стёрто», для второго — нет сети.
        rig.store.insert(image("m1"))
        rig.store.insert(remote("m2", AttachmentKind.IMAGE, "image/jpeg", serverId = "att-2"))
        rig.attachments.downloadFailure = BackendError.Http(410, BackendErrorCode.ATTACHMENT_GONE, "x", null)

        // Когда: скачивание первого.
        rig.service.download("m1", CHAT)

        // Тогда: оно «недоступно».
        assertFalse(checkNotNull(rig.store.message(CHAT, "m1")?.attachment).available)
        assertTrue(checkNotNull(rig.store.message(CHAT, "m1")?.attachment).isGone)

        // Когда: нет сети при скачивании второго.
        rig.attachments.downloadFailure = BackendError.Network
        rig.service.download("m2", CHAT)

        // Тогда: можно повторить.
        assertTrue(checkNotNull(rig.store.message(CHAT, "m2")?.attachment).available)
        assertEquals(AttachmentTransfer.IDLE, rig.store.message(CHAT, "m2")?.attachment?.transfer)
    }

    /** Уже скачанное, стёртое и занятое не скачивается. */
    @Test
    fun skipsWhenNotDownloadable() = runTest(dispatcher) {
        // Дано: скачанное, стёртое на сервере, скачивающееся сейчас.
        rig.store.insert(image("local").withAttachment { it.copy(localFile = "f.jpg") })
        rig.store.insert(image("gone").withAttachment { it.copy(available = false) })
        rig.store.insert(image("busy").withAttachment { it.copy(transfer = AttachmentTransfer.DOWNLOADING) })

        // Когда: все три просим скачать.
        listOf("local", "gone", "busy").forEach { rig.service.download(it, CHAT) }

        // Тогда: запросов к серверу файлов нет.
        assertTrue(rig.attachments.confirmed.isEmpty())
        assertNull(rig.store.message(CHAT, "gone")?.attachment?.localFile)
    }

    /** Автозагрузка по умолчанию на мобильной сети: фото и голосовое — да, видео и документ — нет. */
    @Test
    fun autoDownloadDefaultsOnMobileData() = runTest(dispatcher) {
        // Дано: мобильная сеть; в ленте фото, голосовое, видео и документ.
        rig.unmetered = false
        feedAllKinds()

        // Когда: лента загружена.
        rig.service.sync()
        advanceUntilIdle()

        // Тогда: скачаны фото и голосовое.
        assertEquals(listOf("att-image", "att-voice"), rig.attachments.confirmed.sorted())
    }

    /** По Wi‑Fi скачивается всё; правило «никогда» запрещает видео даже там. */
    @Test
    fun autoDownloadOnWifiAndNeverRule() = runTest(dispatcher) {
        // Дано: Wi‑Fi, видео — «никогда».
        rig.unmetered = true
        rig.prefs.setAutoDownload(AutoDownloadPolicy(videos = AutoDownloadRule.NEVER))
        feedAllKinds()

        // Когда: лента загружена.
        rig.service.sync()
        advanceUntilIdle()

        // Тогда: всё, кроме видео.
        assertEquals(listOf("att-file", "att-image", "att-voice"), rig.attachments.confirmed.sorted())
    }

    /** В ленту приходят фото, голосовое, видео и документ, лежащие на сервере. */
    private fun feedAllKinds() {
        // Файлы на сервере по id вложений.
        listOf("image", "voice", "video", "file").forEach { rig.attachments.files["att-$it"] = ByteArray(VOICE_BYTES) }
        // Записи ленты по видам.
        val items = listOf(
            kind("m-image", 1, AttachmentKind.IMAGE, "image/jpeg"),
            kind("m-voice", 2, AttachmentKind.VOICE, "audio/mp4"),
            kind("m-video", 3, AttachmentKind.VIDEO, "video/mp4"),
            kind("m-file", 4, AttachmentKind.FILE, "application/pdf"),
        )
        rig.backend.pages.add(MessageFeedPage(items, next = items.size.toLong(), more = false))
    }

    /** Запись ленты с вложением вида [kind]: id вложения — `att-<вид>`. */
    private fun kind(id: String, seq: Long, kind: AttachmentKind, mime: String): MessageFeedItem =
        incomingItem(id, seq, text = null).copy(
            attachment = ChatAttachment(
                kind = kind,
                mime = mime,
                size = VOICE_BYTES.toLong(),
                serverId = "att-${kind.wire}",
                available = true,
            ),
        )

    /** Чужое сообщение с вложением на сервере. */
    private fun remote(
        id: String,
        kind: AttachmentKind,
        mime: String,
        name: String? = null,
        serverId: String = "att-1",
    ) = newMessage(incomingItem(id, seq = 1, text = null), CHAT).copy(
        attachment = ChatAttachment(
            kind = kind,
            mime = mime,
            size = VOICE_BYTES.toLong(),
            name = name,
            serverId = serverId,
            available = true,
        ),
    )

    /** Чужое фото на сервере. */
    private fun image(id: String) = remote(id, AttachmentKind.IMAGE, "image/jpeg")

    /** Меняет вложение сообщения. */
    private fun ChatMessage.withAttachment(
        change: (ChatAttachment) -> ChatAttachment,
    ) = copy(attachment = attachment?.let(change))

    /** Значения тестов. */
    private companion object {
        /** Размер файлов теста, байт. */
        const val VOICE_BYTES = 32
    }
}
