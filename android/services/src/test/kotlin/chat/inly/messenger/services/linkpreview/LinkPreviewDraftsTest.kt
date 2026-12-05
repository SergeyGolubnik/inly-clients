/*
 * LinkPreviewDraftsTest.kt
 * Inly Android · Services · Тесты превью ссылок
 *
 * Что проверяет: черновик превью для поля ввода (настройка, картинка, повтор той же ссылки, брошенный файл) и правила
 * адресов загрузчика — только https с именем хоста, без частных и петлевых адресов (C-0053, ADR-073).
 */

package chat.inly.messenger.services.linkpreview

import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.services.messages.AttachmentPreparer
import chat.inly.messenger.services.messages.PrepareFailure
import chat.inly.messenger.services.messages.PrepareOutcome
import chat.inly.messenger.services.testing.FakeChatPreferences
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress

class LinkPreviewDraftsTest {
    private class Loader : LinkPreviewLoader {
        val asked = mutableListOf<String>()
        var image: ByteArray? = byteArrayOf(1, 2, 3)

        override suspend fun load(url: String): LoadedLinkPreview {
            asked += url
            return LoadedLinkPreview(LinkPreview(url, "Заголовок"), image)
        }
    }

    private class Preparer : AttachmentPreparer {
        override suspend fun photo(source: String, hd: Boolean) = failed()
        override suspend fun video(source: String, hd: Boolean) = failed()
        override suspend fun document(source: String) = failed()
        override suspend fun voice(recording: File, durationMs: Int) = failed()
        override suspend fun linkImage(image: ByteArray): PrepareOutcome = PrepareOutcome.Ready(
            ChatAttachment(
                kind = AttachmentKind.IMAGE,
                mime = "image/jpeg",
                size = image.size.toLong(),
                localFile = "p.jpg",
            ),
        )

        private fun failed() = PrepareOutcome.Failed(PrepareFailure.UNSUPPORTED)
    }

    private val loader = Loader()
    private val prefs = FakeChatPreferences()
    private val removed = mutableListOf<String>()
    private val drafts = LinkPreviewDrafts(loader, Preparer(), prefs) { removed += it }

    @Test
    fun draftHasImageAndSameLinkIsNotLoadedTwice() = runTest {
        val first = drafts.build("смотри https://example.org/a")
        val again = drafts.build("смотри https://example.org/a !")

        assertEquals(LinkPreview("https://example.org/a", "Заголовок", image = true), first?.preview)
        assertEquals("p.jpg", first?.image?.localFile)
        assertEquals(first, again)
        assertEquals(listOf("https://example.org/a"), loader.asked)
    }

    @Test
    fun noImageMeansPreviewWithoutImage() = runTest {
        loader.image = null
        val draft = drafts.build("https://example.org/a")
        assertFalse(draft!!.preview.image)
        assertNull(draft.image)
    }

    @Test
    fun switchedOffOrNoLinkBuildsNothing() = runTest {
        assertNull(drafts.build("без ссылки"))
        prefs.setLinkPreviews(false)
        assertNull(drafts.build("https://example.org/a"))
        assertTrue(loader.asked.isEmpty())
    }

    @Test
    fun discardedDraftRemovesImageFile() = runTest {
        val draft = drafts.build("https://example.org/a")!!
        drafts.discard(draft)
        assertEquals(listOf("p.jpg"), removed)
        drafts.build("https://example.org/a")
        assertEquals(2, loader.asked.size) // брошенный не отдаётся повторно
    }

    @Test
    fun loaderAllowsOnlyPublicHttpsNames() {
        assertNotNull(HttpLinkPreviewLoader.allowed("https://example.org/a"))
        assertNull(HttpLinkPreviewLoader.allowed("http://example.org/a"))
        assertNull(HttpLinkPreviewLoader.allowed("https://127.0.0.1/a"))
        assertNull(HttpLinkPreviewLoader.allowed("https://[::1]/a"))
        assertNull(HttpLinkPreviewLoader.allowed("https://printer.local/"))
        assertNull(HttpLinkPreviewLoader.allowed("https://intranet/"))

        val private = listOf(
            "10.0.0.1",
            "192.168.1.1",
            "172.16.0.1",
            "127.0.0.1",
            "169.254.1.1",
            "100.64.0.1",
            "::1",
            "fd00::1",
        )
        for (address in private) assertTrue(address, PublicDns.isPrivate(InetAddress.getByName(address)))
        // 198.18/15 — подмена DNS у VPN на Mac владельца: не частный, иначе превью на десктопе не работало бы.
        for (address in listOf("93.184.216.34", "198.18.0.5", "2606:4700::1")) {
            assertFalse(address, PublicDns.isPrivate(InetAddress.getByName(address)))
        }
    }
}
