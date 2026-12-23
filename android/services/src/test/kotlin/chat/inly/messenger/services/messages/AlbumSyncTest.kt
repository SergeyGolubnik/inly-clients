/*
 * AlbumSyncTest.kt
 * Inly Android · Services · Тесты
 *
 * Что делает: проверяет очередь, копии фото, хранение и перенос альбомов группы.
 * Зачем: фото альбома не должно пропасть из-за предела истории, а копия — остаться после изъятия.
 * Связи: MessagesRig, MessagesStore, HistoryMessage, shareAlbums.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.albums.AlbumChange
import chat.inly.messenger.models.albums.AlbumCopy
import chat.inly.messenger.models.albums.AlbumPhoto
import chat.inly.messenger.models.albums.AlbumShare
import chat.inly.messenger.models.albums.GroupAlbums
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessagesTuning
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.devices.HistoryMessage
import chat.inly.messenger.services.groups.shareAlbums
import chat.inly.messenger.services.messages.history.MessageRow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Альбомы на тестовой истории и транспорте. */
class AlbumSyncTest {
    /** Изолированные файлы стенда. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Общий тестовый диспетчер очереди и синхронизации. */
    private val dispatcher = StandardTestDispatcher()

    /** Сервис и хранилище с управляемыми ответами сервера. */
    private val rig by lazy { MessagesRig(folder.root, dispatcher) }

    /** Ключ семейного чата. */
    private val group = GroupChat.key("g1")

    /** Создание альбома. */
    private val create = AlbumChange.create("Дача")

    /** Id фото в чате. */
    private val photoId = "73e06256-7eaa-494b-9a26-137a15cec480"

    /** Фото в альбоме. */
    private val add =
        create.copy(op = "63fc7fea-53be-4b13-90f4-4b870ba18cab", rev = 2, name = null, add = listOf(photoId))

    /** Копия для нового участника. */
    private val copy =
        add.copy(op = "0b0f2b0e-4a53-4f0c-9a55-0d5f3c8f3f10", rev = 3, add = null, copy = photoId, at = 1)

    /** Завершаем фоновые задачи стенда. */
    @After
    fun stop() = rig.close()

    /** Вложение-фото с файлом [file]. */
    private fun image(file: String?) =
        ChatAttachment(kind = AttachmentKind.IMAGE, mime = "image/jpeg", size = 3, localFile = file)

    /** Полученная строка истории с действием [change]. */
    private fun row(change: AlbumChange, attachment: ChatAttachment? = null) =
        ChatMessage(change.op, null, group, false, createdAt = 1, alb = change, attachment = attachment)

    /** Копия ждёт сеть вместе с файлом, уходит тихо с прежним ключом, а лишний файл стирается. */
    @Test
    fun copyQueue() = runTest(dispatcher) {
        val file = rig.files.write(byteArrayOf(1, 2, 3), "jpg")
        val original = ChatMessage(photoId, null, group, false, createdAt = 1, attachment = image(file))
        rig.store.edit(group) { listOf(original, row(create), row(add)) }
        rig.backend.sendFailure = BackendError.Network
        val share = AlbumShare(emptyList(), listOf(AlbumCopy(copy, AlbumPhoto(photoId, 1, original))))
        rig.service.shareAlbums(group, share, dispatcher) { true }
        val pending = rig.store.messages(group).last()
        val spare = pending.attachment?.localFile.orEmpty()
        assertTrue(spare != file && spare in rig.files.stored)
        assertTrue(GroupAlbums.from(rig.store.messages(group)).pending)
        rig.backend.sendFailure = null
        rig.sender.resendPending()
        val sent = rig.backend.sent.last()
        assertEquals(pending.clientId, sent.clientId)
        assertEquals(copy, sent.alb)
        assertNotNull(sent.attachmentId)
        assertTrue(sent.silent)
        assertFalse(spare in rig.files.stored)
        assertTrue(file in rig.files.stored)
        assertFalse(GroupAlbums.from(rig.store.messages(group)).pending)
    }

    /** Изъятие стирает принятую копию с файлом, удалённый альбом не воскресает. */
    @Test
    fun removal() {
        val file = rig.files.write(byteArrayOf(1), "jpg")
        rig.store.edit(group) { listOf(row(create), row(add), row(copy, image(file))) }
        assertEquals(file, GroupAlbums.from(rig.store.messages(group)).albums.single().photos.single().localFile)
        val drop = add.copy(op = "d1f7a6de-5f0e-4a52-8d0c-0c1b7a1f9a77", rev = 4, add = null, drop = listOf(photoId))
        rig.store.edit(group) { it + row(drop) }
        assertFalse(file in rig.files.stored)
        assertTrue(rig.store.messages(group).none { it.alb?.copy != null })
        // Удаление альбома целиком тоже забирает файлы копий.
        val second = rig.files.write(byteArrayOf(1), "jpg")
        val remove = row(create.copy(op = "9c1e2b0e-4a53-4f0c-9a55-0d5f3c8f3f10", rev = 5, name = null, removed = true))
        rig.store.edit(group) { listOf(row(create), row(add), row(copy, image(second))) }
        rig.store.edit(group) { it + remove }
        assertEquals(listOf(remove), rig.store.messages(group))
        assertFalse(second in rig.files.stored)
    }

    /** Копия принадлежит фото: удаление одного альбома не отнимает её у другого. */
    @Test
    fun copyOutlivesItsAlbum() {
        val file = rig.files.write(byteArrayOf(1), "jpg")
        val other = "5b7e2b0e-4a53-4f0c-9a55-0d5f3c8f3f10"
        val named = create.copy(id = other, op = "1c1e2b0e-4a53-4f0c-9a55-0d5f3c8f3f10")
        val filled = add.copy(id = other, op = "2c1e2b0e-4a53-4f0c-9a55-0d5f3c8f3f10")
        val remove = create.copy(op = "9c1e2b0e-4a53-4f0c-9a55-0d5f3c8f3f10", rev = 5, name = null, removed = true)
        rig.store.edit(group) { listOf(row(create), row(add), row(copy, image(file)), row(named), row(filled)) }
        rig.store.edit(group) { it + row(remove) }
        assertEquals(file, GroupAlbums.from(rig.store.messages(group)).albums.single().photos.single().localFile)
        // Второго альбома тоже нет — копия больше не нужна.
        rig.store.edit(group) { it + row(remove.copy(id = other, op = "3c1e2b0e-4a53-4f0c-9a55-0d5f3c8f3f10")) }
        assertFalse(file in rig.files.stored)
        assertEquals(2, rig.store.messages(group).size)
    }

    /** Предел истории не вытесняет фото альбома, а соседнее старое фото вытесняет. */
    @Test
    fun albumOutlivesLimit() {
        val file = rig.files.write(byteArrayOf(1), "jpg")
        val other = rig.files.write(byteArrayOf(1), "jpg")
        val old = ChatMessage(photoId, null, group, false, createdAt = 0, attachment = image(file))
        val texts = List(MessagesTuning.MAX_MESSAGES_PER_CHAT) {
            ChatMessage("m$it", null, group, false, createdAt = it + 1L, text = "Hello")
        }
        val spare = old.copy(id = "x", attachment = image(other))
        rig.store.edit(group) { listOf(old, spare, row(create), row(add)) + texts }
        assertTrue(file in rig.files.stored)
        assertFalse(other in rig.files.stored)
        assertEquals(file, GroupAlbums.from(rig.store.messages(group)).albums.single().photos.single().localFile)
    }

    /** База, архив и пакет истории сохраняют действия; копия без файла и личный чат не принимаются. */
    @Test
    fun storage() {
        for (change in listOf(create, add, copy)) {
            val message = row(change, image(null).takeIf { change.copy != null })
            assertEquals(change, MessageRow.of(StoredMessage.of(message)).toStored().toModel().alb)
            val packed = HistoryMessage.of(message)
            assertEquals(change, packed.toModel(group)?.alb)
            assertNull(packed.toModel(CHAT))
        }
        assertNull(HistoryMessage.of(row(copy)).toModel(group))
        assertNull(HistoryMessage.of(row(create, image(null))).toModel(group))
    }

    /** «Удалить у всех» рассылает изъятие; просто «убрать» не трогает сообщение. */
    @Test
    fun deleteForEveryone() = runTest(dispatcher) {
        val mine = ChatMessage(photoId, "c1", group, true, createdAt = 1, attachment = image(null))
        rig.store.edit(group) { listOf(mine, row(create), row(add)) }
        assertNull(rig.service.deleteForEveryone(photoId, group))
        assertEquals(listOf(photoId), rig.backend.sent.single().alb?.drop)
        assertTrue(GroupAlbums.from(rig.store.messages(group)).albums.single().photos.isEmpty())
    }

    /** Неверные действия и копия без фото не отправляются. */
    @Test
    fun invalid() = runTest(dispatcher) {
        assertEquals(MessageFailure.REJECTED, rig.service.changeAlbum(CHAT, create))
        assertEquals(MessageFailure.REJECTED, rig.service.changeAlbum(group, create.copy(rev = 0)))
        assertEquals(MessageFailure.REJECTED, rig.service.changeAlbum(group, copy))
        assertEquals(MessageFailure.REJECTED, rig.service.changeAlbum(group, create, image("x.jpg")))
        assertTrue(rig.backend.sent.isEmpty())
    }
}
