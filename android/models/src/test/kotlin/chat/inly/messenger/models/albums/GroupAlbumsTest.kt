/*
 * GroupAlbumsTest.kt
 * Inly Android · Models · Тесты
 *
 * Что делает: проверяет свод альбомов при любом порядке доставки, права на фото и набор для нового участника.
 * Зачем: одновременные правки не должны терять фото, а удалённое у всех не должно вернуться (ADR-107).
 * Связи: GroupAlbums, AlbumChange, Album.
 */

package chat.inly.messenger.models.albums

import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/** Альбомы без сети и диска. */
class GroupAlbumsTest {
    /** Создание альбома. */
    private val create = AlbumChange.create(" Дача ")

    /** Id трёх фото. */
    private val ids = List(3) { UUID.randomUUID().toString() }

    /** Фото чата с файлом на устройстве. */
    private fun photo(id: String, at: Long, file: String? = "$id.jpg") = ChatMessage(
        id,
        null,
        "g:g1",
        false,
        createdAt = at,
        attachment = ChatAttachment(kind = AttachmentKind.IMAGE, mime = "image/jpeg", size = 1, localFile = file),
    )

    /** Строка истории с действием. */
    private fun row(change: AlbumChange, at: Long = 10) =
        ChatMessage(change.op, null, "g:g1", false, createdAt = at, alb = change)

    /** Действие с заданным порядком. */
    private fun change(rev: Int, op: Int, fill: AlbumChange.() -> AlbumChange) =
        AlbumChange(create.id, "00000000-0000-4000-8000-00000000000$op", rev).fill()

    /** Одновременные добавления складываются, изъятие касается только своего фото, порядок прихода не важен. */
    @Test
    fun concurrent() {
        val rows = listOf(
            row(create),
            row(change(2, 1) { copy(add = ids.take(2)) }),
            row(change(2, 2) { copy(add = listOf(ids[2])) }),
            row(change(2, 3) { copy(name = "Море") }),
            row(change(3, 1) { copy(drop = listOf(ids[0])) }),
        )
        val photos = ids.mapIndexed { index, id -> photo(id, index + 1L) }
        for (order in listOf(rows, rows.reversed(), rows + rows)) {
            val album = GroupAlbums.from(order + photos).albums.single()
            assertEquals("Море", album.name)
            assertEquals(listOf(ids[2], ids[1]), album.photos.map { it.messageId })
            assertEquals(3, album.rev)
        }
        // Повторное добавление возвращает фото.
        val again = row(change(4, 1) { copy(add = listOf(ids[0])) })
        assertEquals(3, GroupAlbums.from(rows + photos + again).albums.single().photos.size)
        // Удаление сильнее более поздней правки.
        val removed = row(change(2, 9) { copy(removed = true) })
        assertTrue(GroupAlbums.from(rows + photos + removed).albums.isEmpty())
    }

    /** Удалённое у всех не видно даже при наличии копии; копия помечается на удаление. */
    @Test
    fun deletedOriginal() {
        val add = row(change(2, 1) { copy(add = listOf(ids[0])) })
        val copy = photo("c1", 20).copy(alb = change(3, 1) { copy(copy = ids[0], at = 1) })
        val live = listOf(row(create), add, copy)
        assertEquals("c1.jpg", GroupAlbums.from(live).albums.single().photos.single().localFile)
        assertTrue(GroupAlbums.staleCopies(live).isEmpty())
        val deleted = live + photo(ids[0], 1).copy(deleted = true, attachment = null)
        assertTrue(GroupAlbums.from(deleted).albums.single().photos.isEmpty())
        assertEquals(setOf(copy), GroupAlbums.staleCopies(deleted))
        // Изъятие новичку: исходного сообщения у него нет.
        val drop = GroupAlbums.dropEverywhere(live, ids[0]).single()
        assertEquals(4, drop.rev)
        assertEquals(setOf(copy), GroupAlbums.staleCopies(live + row(drop)))
        // Копия раньше своего добавления ждёт.
        assertTrue(GroupAlbums.staleCopies(listOf(row(create), copy)).isEmpty())
    }

    /** Новичку уходят прежние действия дословно и копии только прежних фото; второй раз — ничего. */
    @Test
    fun newcomer() {
        val add = change(2, 1) { copy(add = ids) }
        val drop = change(3, 1) { copy(drop = listOf(ids[1])) }
        // Третье фото отправлено после вступления, оно у новичка есть.
        val history = listOf(photo(ids[0], 1), photo(ids[1], 2), photo(ids[2], 60)) +
            listOf(create, add, drop).map { row(it) }
        val share = GroupAlbums.missing(history, joinedAt = 50)
        assertEquals(listOf(create, drop, add), share.changes)
        assertEquals(listOf(ids[0]), share.copies.map { it.change.copy })
        assertTrue(share.copies.single().change.valid)
        val sent = share.changes.map { row(it, 70).copy(id = it.op + "2") } +
            photo("c1", 71).copy(alb = share.copies.single().change)
        assertTrue(GroupAlbums.missing(history + sent, joinedAt = 50).isEmpty)
        // Без файла делиться нечем.
        assertTrue(GroupAlbums.missing(listOf(photo(ids[0], 1, null), row(create), row(add)), 50).copies.isEmpty())
    }

    /** В альбом годятся только обычные отправленные фото без таймера. */
    @Test
    fun candidates() {
        val album = Album(create.id, "Дача", emptyList(), 1)
        val timed = photo(ids[1], 2).copy(disappearS = 60)
        val file = photo(ids[2], 3).let { it.copy(attachment = it.attachment?.copy(kind = AttachmentKind.FILE)) }
        assertEquals(listOf(ids[0]), GroupAlbums.candidates(listOf(photo(ids[0], 1), timed, file), album).map { it.id })
    }

    /** Ровно одно действие, создание только с названием, пачки в пределах контракта. */
    @Test
    fun validation() {
        assertEquals("Дача", create.name)
        assertTrue(create.valid)
        assertFalse(create.copy(rev = 2, add = ids).valid)
        assertFalse(create.copy(name = null, add = ids).valid)
        assertFalse(create.copy(name = " ").valid)
        assertFalse(create.copy(rev = 2, name = null, add = emptyList()).valid)
        assertFalse(create.copy(rev = 2, name = null, add = listOf(ids[0], ids[0])).valid)
        assertFalse(create.copy(rev = 2, name = null, copy = ids[0]).valid)
        assertFalse(create.copy(rev = 2, name = null, removed = false).valid)
        val album = Album(create.id, "Дача", emptyList(), 1)
        assertNull(album.rename(" Дача "))
        val parts = album.add(List(120) { UUID.randomUUID().toString() })
        assertEquals(listOf(2, 3, 4), parts.map { it.rev })
        assertTrue(parts.all { it.valid } && album.remove().valid)
    }
}
