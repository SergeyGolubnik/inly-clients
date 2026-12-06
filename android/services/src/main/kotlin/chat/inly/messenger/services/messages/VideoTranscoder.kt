/*
 * VideoTranscoder.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: описывает перекодирование видео для чата в MP4 (H.264 + AAC): обычное качество — короткая сторона не
 * больше 720 px, «HD» — не больше 1080 px.
 * Зачем: меньше трафика и места на сервере, один формат для всех телефонов (iOS: AVAssetExportSession со средним
 * качеством или 1920×1080); видео с камеры Android часто HEVC и 4K — у получателей оно не играет и не влезает в 25 МБ.
 * Связи: реализует Media3VideoTranscoder; вызывает AndroidAttachmentPreparer.
 */

package chat.inly.messenger.services.messages

import android.net.Uri
import java.io.File

/** Перекодирование видео. */
internal fun interface VideoTranscoder {
    /**
     * Перекодирует [source] в MP4 [output]; [hd] — крупнее. `true` — файл готов; `false` — не получилось
     * (формат, память, кодек), и вызывающий решает, годится ли исходник как есть.
     */
    suspend fun transcode(source: Uri, output: File, hd: Boolean): Boolean

    /**
     * Видеокружок (C-0054): [source] → квадрат [side] px по центру кадра в MP4 [output]; `false` — не получилось.
     */
    suspend fun videoNote(source: Uri, output: File, side: Int): Boolean = false
}
