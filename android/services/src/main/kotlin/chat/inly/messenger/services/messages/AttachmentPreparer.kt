/*
 * AttachmentPreparer.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: готовит вложение к отправке и кладёт файл в папку вложений: фото — JPEG (большая сторона ≤ 2048 px,
 * «HD» — 4096), видео — MP4 как есть, документ — копия с именем и типом, голосовое — копия записи; размер файла не
 * больше предела сервера.
 * Зачем: меньше трафика и места на сервере, один формат на вид (решения 16.10 в плане вложений iOS); системные выбор
 * фото (Photo Picker) и документов (SAF) отдают временный доступ к файлу — копия нужна, чтобы он пережил сессию.
 * Связи: реализует AndroidAttachmentPreparer; пользуется ViewModel чата и «Поделиться»; аналог на iOS —
 * AttachmentPreparer.swift. Видео перекодируется Media3 Transformer (на iOS — AVAssetExportSession), ADR-A42.
 */

package chat.inly.messenger.services.messages

import java.io.File

/** Подготовка вложений. Источник — адрес `content://` или `file://` в виде строки. */
public interface AttachmentPreparer {
    /** Фото [source] как JPEG; [hd] — крупнее (4096 px и качество выше). */
    public suspend fun photo(source: String, hd: Boolean): PrepareOutcome

    /** Видео [source] как MP4 (H.264 + AAC; [hd] — крупнее), если оно укладывается в предел сервера. */
    public suspend fun video(source: String, hd: Boolean = false): PrepareOutcome

    /** Документ [source]: копия с исходным именем и типом. */
    public suspend fun document(source: String): PrepareOutcome

    /** Голосовое из записи [recording] длиной [durationMs]; запись после копирования удаляется. */
    public suspend fun voice(recording: File, durationMs: Int): PrepareOutcome

    /**
     * Картинка превью ссылки (C-0053, ADR-073) из байтов [image]: JPEG ≤ [PhotoGeometry.LINK_SIDE] px по большей
     * стороне и ≤ [PhotoGeometry.LINK_MAX_BYTES]; не вышло — без картинки.
     */
    public suspend fun linkImage(image: ByteArray): PrepareOutcome = PrepareOutcome.Failed(PrepareFailure.UNSUPPORTED)

    /**
     * Видеокружок (C-0054, ADR-074) из записи [recording] длиной [durationMs]: квадрат
     * [chat.inly.messenger.models.messages.MessagesTuning.VIDEO_NOTE_SIDE] px, H.264 + AAC; запись удаляется.
     */
    public suspend fun videoNote(recording: File, durationMs: Int): PrepareOutcome {
        recording.delete()
        return PrepareOutcome.Failed(PrepareFailure.UNSUPPORTED)
    }
}
