/*
 * FakeAttachmentPreparer.kt
 * Inly Android · Services · Тестовые фейки
 *
 * Что делает: подготовка вложений для тестов: отдаёт готовое вложение или причину отказа, запоминает вызовы.
 * Зачем: ViewModel чата проверяется без ImageDecoder и без файлов.
 * Связи: подменяет AttachmentPreparer; боевая реализация — AndroidAttachmentPreparer (внутри :services).
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.services.messages.AttachmentPreparer
import chat.inly.messenger.services.messages.PrepareFailure
import chat.inly.messenger.services.messages.PrepareOutcome
import java.io.File

/** Подготовка вложений в памяти. */
public class FakeAttachmentPreparer : AttachmentPreparer {
    /** Что вернуть вместо готового вложения; `null` — готово. */
    public var failure: PrepareFailure? = null

    /** Вызовы: `вид:источник[:hd]`. */
    public val calls: MutableList<String> = mutableListOf()

    /** Фото. */
    override suspend fun photo(source: String, hd: Boolean): PrepareOutcome {
        calls += "photo:$source:$hd"
        return outcome(AttachmentKind.IMAGE, "image/jpeg", if (hd) HD_SIZE else SIZE)
    }

    /** Видео. */
    override suspend fun video(source: String, hd: Boolean): PrepareOutcome {
        calls += if (hd) "video:$source:hd" else "video:$source"
        return outcome(AttachmentKind.VIDEO, "video/mp4", SIZE)
    }

    /** Документ. */
    override suspend fun document(source: String): PrepareOutcome {
        calls += "document:$source"
        return outcome(AttachmentKind.FILE, "application/pdf", SIZE, name = "report.pdf")
    }

    /** Голосовое. */
    override suspend fun voice(recording: File, durationMs: Int): PrepareOutcome {
        calls += "voice:$durationMs"
        return outcome(AttachmentKind.VOICE, "audio/mp4", SIZE, durationMs = durationMs)
    }

    /** Видеокружок: квадрат 400 с признаком кружка (C-0054). */
    override suspend fun videoNote(recording: File, durationMs: Int): PrepareOutcome {
        calls += "videoNote:$durationMs"
        return when (val outcome = outcome(AttachmentKind.VIDEO, "video/mp4", SIZE, durationMs = durationMs)) {
            is PrepareOutcome.Ready -> PrepareOutcome.Ready(
                outcome.attachment.copy(width = NOTE_SIDE, height = NOTE_SIDE, videoNote = true),
            )
            is PrepareOutcome.Failed -> outcome
        }
    }

    /** Итог по заданному отказу. */
    private fun outcome(
        kind: AttachmentKind,
        mime: String,
        size: Long,
        name: String? = null,
        durationMs: Int? = null,
    ): PrepareOutcome = failure?.let { PrepareOutcome.Failed(it) } ?: PrepareOutcome.Ready(
        ChatAttachment(kind, mime, size, name = name, durationMs = durationMs, localFile = "prepared-${calls.size}"),
    )

    /** Размеры готовых файлов. */
    private companion object {
        /** Обычный размер, байт. */
        const val SIZE = 2_048L

        /** Размер «HD», байт. */
        const val HD_SIZE = 8_192L

        /** Сторона кружка, px. */
        const val NOTE_SIDE = 400
    }
}
