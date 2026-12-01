package chat.inly.messenger.services.backend.dto

import chat.inly.messenger.services.e2e.SealedMessagesBackend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** C-0060: сообщение, зашифрованное не для этого устройства, — заглушка, а файл не скачивается. */
class SealedForOthersTest {
    private val photo = FeedAttachmentDto(
        id = "A",
        kind = "image",
        mime = "application/octet-stream",
        size = 10,
        available = true,
    )

    @Test
    fun encryptedPhotoWithoutEnvelopeIsUnreadable() {
        val item = FeedItemDto(id = "1", seq = 1, contactId = "c", attachment = photo.copy(encrypted = true)).toItem(0)
        assertEquals(SealedMessagesBackend.unreadable(), item.text)
        assertFalse(item.attachment!!.available)
    }

    @Test
    fun emptyTextWithoutEnvelopeIsUnreadable() {
        val item = FeedItemDto(id = "1", seq = 1, contactId = "c").toItem(0)
        assertEquals(SealedMessagesBackend.unreadable(), item.text)
    }

    @Test
    fun openPhotoAndDeletedStayAsIs() {
        assertTrue(FeedItemDto(id = "1", seq = 1, contactId = "c", attachment = photo).toItem(0).attachment!!.available)
        assertEquals(null, FeedItemDto(id = "1", seq = 1, contactId = "c", deleted = true).toItem(0).text)
        assertEquals("hi", FeedItemDto(id = "1", seq = 1, contactId = "c", text = "hi").toItem(0).text)
    }

    /** ERR-0077: своё сервер возвращает отправителю без тела и конверта — текст не трогаем, локальный остаётся. */
    @Test
    fun ownSealedEchoKeepsNoPlaceholder() {
        val echo = FeedItemDto(id = "1", seq = 1, contactId = "c", direction = "out", clientId = "k").toItem(0)
        assertEquals(null, echo.text)
        val sealedPhoto = photo.copy(encrypted = true)
        val photoEcho = FeedItemDto(id = "2", seq = 2, contactId = "c", direction = "out", attachment = sealedPhoto)
        assertTrue(photoEcho.toItem(0).attachment!!.available)
    }
}
