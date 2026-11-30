/*
 * AttachmentMimeTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет расширение скачанного файла: у документа — из имени, иначе по типу содержимого, незнакомый
 * тип — `bin`; длинное и пустое расширение имени не принимается.
 * Зачем: система открывает файл по расширению и типу; неверное расширение — «нет приложения для файла».
 * Связи: проверяет AttachmentMime.
 */

package chat.inly.messenger.services.messages

import org.junit.Assert.assertEquals
import org.junit.Test

/** Тесты расширений вложений. */
class AttachmentMimeTest {
    /** Документ сохраняет расширение имени в нижнем регистре. */
    @Test
    fun documentNameWins() {
        assertEquals("pdf", AttachmentMime.extension("application/octet-stream", "Счёт.PDF"))
        assertEquals("docx", AttachmentMime.extension("application/pdf", "отчёт.v2.docx"))
    }

    /** Без имени расширение берётся по типу; параметры типа (`; codecs`) отбрасываются. */
    @Test
    fun mimeTableCoversAttachmentKinds() {
        assertEquals("jpg", AttachmentMime.extension("image/jpeg", null))
        assertEquals("mp4", AttachmentMime.extension("video/mp4", null))
        assertEquals("m4a", AttachmentMime.extension("audio/mp4; codecs=mp4a.40.2", null))
        assertEquals("heic", AttachmentMime.extension("IMAGE/HEIC", null))
    }

    /** Незнакомый тип, имя без расширения и слишком длинный «хвост» дают `bin`. */
    @Test
    fun unknownFallsBackToBin() {
        assertEquals("bin", AttachmentMime.extension("application/x-unknown", null))
        assertEquals("bin", AttachmentMime.extension("application/x-unknown", "README"))
        assertEquals("bin", AttachmentMime.extension("application/x-unknown", "архив.слишком-длинное-расширение"))
    }
}
