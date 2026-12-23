/*
 * AlbumsSnapshotTest.kt
 * Inly Android · Десктоп · Тесты
 *
 * Что делает: снимки списка альбомов и открытого альбома в обеих темах.
 * Зачем: видеть список, сетку с фото и пустое место недоступного файла.
 * Связи: AlbumsPane, SnapshotRenderer.
 */
package chat.inly.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import chat.inly.desktop.ui.AlbumsPane
import chat.inly.messenger.models.albums.Album
import chat.inly.messenger.models.albums.AlbumPhoto
import chat.inly.messenger.models.albums.GroupAlbums
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertTrue
import org.junit.Test

/** Альбомы группы на десктопе. */
class AlbumsSnapshotTest {
    /** Список с очередью и альбом с фото. */
    @Test fun themes() {
        // Одноцветные картинки вместо фото.
        val photos = listOf(Color.ORANGE, Color.CYAN).mapIndexed { index, color ->
            val file = File.createTempFile("album", ".png").apply { deleteOnExit() }
            val image = BufferedImage(300, 200, BufferedImage.TYPE_INT_RGB)
            image.createGraphics().apply { this.color = color }.fillRect(0, 0, 300, 200)
            ImageIO.write(image, "png", file)
            val attachment = ChatAttachment(AttachmentKind.IMAGE, "image/png", size = 1, localFile = file.path)
            AlbumPhoto("p$index", 1, ChatMessage("p$index", null, "g:g", false, createdAt = 1, attachment = attachment))
        } + AlbumPhoto("gone", 1, null)
        val list = listOf(Album("a", "Summer at the lake", photos, 2), Album("b", "Birthdays", emptyList(), 1))
        val albums = GroupAlbums(list, pending = false, failedIds = emptyList())
        for (dark in listOf(false, true)) {
            for (opened in listOf(null, "a")) {
                val file = File("build/snapshots/albums-${opened ?: "list"}-${if (dark) "dark" else "light"}.png")
                renderSnapshot(file, 560, 460, dark, settleMs = 700) {
                    Box(Modifier.background(InlyDesktop.colors.screenBackground)) {
                        AlbumsPane(
                            albums, emptyList(), {}, {}, {}, {},
                            canShare = true, disappearing = true, opened = opened, fileOf = ::File,
                        )
                    }
                }
                assertTrue(file.length() > 0)
            }
        }
    }
}
