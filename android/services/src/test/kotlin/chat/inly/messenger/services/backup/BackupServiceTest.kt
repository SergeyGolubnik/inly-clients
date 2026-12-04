/*
 * BackupServiceTest.kt
 * Inly Android · Services · Копия переписки · тесты
 *
 * Что проверяет: копия в папке (protocol/history-transfer.md § Б) — переписка и вложения туда и обратно на «новом
 * телефоне», вложения не грузятся повторно и чистятся, видео по переключателю, без фразы копии нет, чужая фраза — мимо,
 * новая фраза открывает копию после перезаписи заголовка.
 * Связи: BackupService, DirectoryBackupStorage, BackupKeyStore, BackupMedia.
 */

package chat.inly.messenger.services.backup

import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.messages.AttachmentFiles
import chat.inly.messenger.services.messages.MemoryAttachmentFiles
import chat.inly.messenger.services.messages.MessagesSession
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.testing.InMemorySecureStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.random.Random

/** Копия переписки в папке. */
class BackupServiceTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Старый телефон пишет копию с вложениями; новый восстанавливает переписку и файлы ключом той же фразы. */
    @Test
    fun backupAndRestoreWithMedia() = runTest {
        val cloud = DirectoryBackupStorage(folder.newFolder("cloud"))
        val old = phone(withPhrase = true)
        val photo = Random(1).nextBytes(BackupFile.CHUNK + 10)
        val chats = old.chatsWith(photo)
        val saved = old.service.backup(cloud, BackupOptions(media = true))
        assertTrue(saved is BackupOutcome.Saved)
        assertEquals(1, (saved as BackupOutcome.Saved).mediaFiles)
        assertTrue(chats.isNotEmpty())
        // Видео не включено — его файла в папке нет.
        assertEquals(1, cloud.mediaNames().size)

        val fresh = phone(withPhrase = false)
        fresh.keys.rememberRecovered(PHRASE_KEY)
        val restored = fresh.service.restore(cloud)
        assertEquals(RestoreOutcome.Imported(messages = 3, files = 1), restored)
        val message = fresh.session.imported.getValue("c1").first { it.id == "m2" }
        assertArrayEquals(photo, fresh.files.file(message.attachment!!.localFile!!).readBytes())
        // Новой фразы ещё нет — ключ копии взят у прежнего телефона.
        assertArrayEquals(old.keys.mbk(), fresh.keys.mbk())
    }

    /** Повторная копия не грузит вложение заново; выключили вложения — их файлы стёрты. */
    @Test
    fun mediaUploadedOnceAndCleaned() = runTest {
        val root = folder.newFolder("cloud")
        val writes = mutableListOf<String>()
        val cloud = CountingStorage(DirectoryBackupStorage(root), writes)
        val old = phone(withPhrase = true)
        old.chatsWith(Random(2).nextBytes(100))
        old.service.backup(cloud, BackupOptions(media = true))
        old.service.backup(cloud, BackupOptions(media = true))
        assertEquals(1, writes.count { it.startsWith(BackupMedia.DIR) })
        old.service.backup(cloud, BackupOptions(media = false))
        assertEquals(emptySet<String>(), cloud.mediaNames())
    }

    /** Без фразы копии нет; чужая фраза — WrongPhrase; без восстановления — NoPhraseKey; пустая папка — NotFound. */
    @Test
    fun refusals() = runTest {
        val cloud = DirectoryBackupStorage(folder.newFolder("cloud"))
        assertEquals(BackupOutcome.NoPhrase, phone(withPhrase = false).service.backup(cloud))
        val fresh = phone(withPhrase = false)
        assertEquals(RestoreOutcome.NoPhraseKey, fresh.service.restore(cloud))
        assertEquals(RestoreOutcome.NotFound, fresh.service.restore(cloud, PHRASE_KEY))
        phone(withPhrase = true).also { it.chatsWith(ByteArray(1)) }.service.backup(cloud)
        assertEquals(RestoreOutcome.WrongPhrase, fresh.service.restore(cloud, ByteArray(32) { 7 }))
    }

    /** Новая фраза: заголовок перезаписан — новая открывает, прежняя нет. */
    @Test
    fun rewrapAfterNewPhrase() = runTest {
        val cloud = DirectoryBackupStorage(folder.newFolder("cloud"))
        val old = phone(withPhrase = true).also { it.chatsWith(ByteArray(1)) }
        old.service.backup(cloud)
        val newKey = ByteArray(32) { 5 }
        old.keys.wrapWithPhrase(newKey)
        assertTrue(old.service.rewrap(cloud))
        assertEquals(RestoreOutcome.WrongPhrase, phone(withPhrase = false).service.restore(cloud, PHRASE_KEY))
        assertTrue(phone(withPhrase = false).service.restore(cloud, newKey) is RestoreOutcome.Imported)
    }

    /**
     * Новый телефон (тот же device_id после восстановления) создал новую фразу раньше, чем вернул переписку: его копия
     * не затирает прежнюю, новая обёртка её не ломает, прежняя фраза открывает её и сохранённый файл убирается.
     */
    @Test
    fun foreignCopyPreservedUntilRestored() = runTest {
        val cloud = DirectoryBackupStorage(folder.newFolder("cloud"))
        phone(withPhrase = true).also { it.chatsWith(ByteArray(1)) }.service.backup(cloud)
        val fresh = phone(withPhrase = false)
        fresh.keys.wrapWithPhrase(ByteArray(32) { 6 })
        assertTrue(fresh.service.rewrap(cloud))
        assertTrue(fresh.service.backup(cloud) is BackupOutcome.Saved)
        assertEquals(2, cloud.backups().size)
        val restored = fresh.service.restore(cloud, PHRASE_KEY)
        assertEquals(RestoreOutcome.Imported(messages = 3, files = 0), restored)
        assertEquals(listOf("$DEVICE${BackupService.EXTENSION}"), cloud.backups())
    }

    /** Файл вложения: туда и обратно; обрезанный — false. */
    @Test
    fun mediaObjectCipher() {
        val key = ByteArray(32) { 3 }
        val plain = Random(4).nextBytes(BackupFile.CHUNK * 2)
        val sealed = ByteArrayOutputStream()
            .also { BackupMedia.seal(ByteArrayInputStream(plain), it, key) }
            .toByteArray()
        val out = ByteArrayOutputStream()
        assertTrue(BackupMedia.open(ByteArrayInputStream(sealed), out, key))
        assertArrayEquals(plain, out.toByteArray())
        val cut = sealed.copyOf(sealed.size / 2)
        assertTrue(!BackupMedia.open(ByteArrayInputStream(cut), ByteArrayOutputStream(), key))
    }

    /** Телефон теста. */
    private inner class Phone(
        val keys: BackupKeyStore,
        val files: AttachmentFiles,
        val session: FakeSession,
        val service: BackupService,
    ) {
        /** Чат: текст, фото [photo] с файлом, видео с файлом. */
        fun chatsWith(photo: ByteArray): Map<String, List<ChatMessage>> {
            val photoName = files.write(photo, "jpg")
            val videoName = files.write(ByteArray(10), "mp4")
            val chats = mapOf(
                "c1" to listOf(
                    ChatMessage(
                        id = "m1",
                        clientId = null,
                        contactId = "c1",
                        outgoing = false,
                        text = "привет",
                        createdAt = 10,
                    ),
                    message("m2", AttachmentKind.IMAGE, "image/jpeg", photoName, photo.size.toLong(), 11),
                    message("m3", AttachmentKind.VIDEO, "video/mp4", videoName, 10, 12),
                ),
            )
            session.chats.value = MessagesState(chats = chats)
            return chats
        }
    }

    private fun message(
        id: String,
        kind: AttachmentKind,
        mime: String,
        file: String,
        size: Long,
        at: Long,
    ) = ChatMessage(
        id = id,
        clientId = null,
        contactId = "c1",
        outgoing = true,
        createdAt = at,
        attachment = ChatAttachment(kind = kind, mime = mime, size = size, localFile = file, serverId = id),
    )

    private fun phone(withPhrase: Boolean): Phone {
        val keys = BackupKeyStore(InMemorySecureStore())
        if (withPhrase) keys.wrapWithPhrase(PHRASE_KEY)
        val files = MemoryAttachmentFiles(folder.newFolder())
        val session = FakeSession(files)
        val service = BackupService(
            messages = { session },
            keys = keys,
            deviceId = { DEVICE },
            tempDir = folder.newFolder(),
            io = Dispatchers.Unconfined,
        )
        return Phone(keys, files, session, service)
    }

    /** Переписка телефона теста. */
    internal class FakeSession(private val files: AttachmentFiles) : MessagesSession {
        /** Чаты телефона. */
        val chats = MutableStateFlow(MessagesState())

        /** Что импортировано. */
        val imported = mutableMapOf<String, List<ChatMessage>>()
        override val state: StateFlow<MessagesState> = chats
        override val attachmentFiles: AttachmentFiles get() = files
        override fun activate() = Unit
        override fun deactivate() = Unit
        override suspend fun sync() = Unit
        override fun openChat(contactId: String?) = Unit
        override fun userTyped(contactId: String) = Unit
        override fun clearChat(contactId: String) = Unit
        override fun keepOnly(contactIds: Set<String>) = Unit
        override suspend fun eraseAll() = Unit
        override fun localFilesSize(): Long = 0
        override fun forgetLocalFiles() = Unit
        override suspend fun importHistory(chats: Map<String, List<ChatMessage>>) {
            imported += chats
        }
    }

    /** Папка, считающая записи. */
    private class CountingStorage(private val inner: BackupStorage, private val writes: MutableList<String>) :
        BackupStorage by inner {
        override fun write(path: String, body: (java.io.OutputStream) -> Unit): Boolean =
            inner.write(path, body).also { writes += path }
    }

    private companion object {
        const val DEVICE = "11111111-2222-3333-4444-555555555555"
        val PHRASE_KEY = ByteArray(32) { 1 }
    }
}
