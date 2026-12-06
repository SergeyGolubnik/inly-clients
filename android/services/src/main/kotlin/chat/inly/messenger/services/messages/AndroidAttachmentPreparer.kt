/*
 * AndroidAttachmentPreparer.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: готовит вложения на Android: фото читает ImageDecoder (поворот по EXIF, HEIC) и сжимает в JPEG, видео
 * и документы копирует из `content://` в папку вложений, голосовое — запись MediaRecorder; размеры, длительность и
 * кадр видео берёт из MediaMetadataRetriever.
 * Зачем: Photo Picker и выбор документов дают временный доступ к файлу без разрешений на всё хранилище (без
 * `READ_MEDIA_*`, план Google Play A5); копия в папке вложений переживает сессию.
 * Связи: реализует AttachmentPreparer; пользуется AttachmentFiles и PhotoGeometry; проверяется на эмуляторе.
 */

package chat.inly.messenger.services.messages

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.MessagesTuning
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/**
 * Подготовка вложений на Android.
 *
 * @property context контекст приложения: доступ к `content://`.
 * @property files папка вложений.
 * @property maxBytes предел файла, байт (с сервера).
 * @property io диспетчер ввода-вывода.
 * @property transcoder перекодирование видео в MP4; `null` — видео копируется как есть (Inly берёт из него кадры).
 */
internal class AndroidAttachmentPreparer(
    private val context: Context,
    private val files: AttachmentFiles,
    private val maxBytes: () -> Long,
    private val io: CoroutineDispatcher,
    private val transcoder: VideoTranscoder? = null,
) : AttachmentPreparer {
    /** Фото → JPEG в папке вложений. */
    override suspend fun photo(source: String, hd: Boolean): PrepareOutcome = withContext(io) {
        try {
            // Картинка, уменьшенная при чтении, и сжатый файл.
            val limit = if (hd) PhotoGeometry.HD_SIDE else PhotoGeometry.STANDARD_SIDE
            val bitmap = decode(Uri.parse(source), limit)
            // Размер кадра запоминается до освобождения картинки.
            val width = bitmap.width
            val height = bitmap.height
            val jpeg = compress(bitmap, if (hd) PhotoGeometry.HD_QUALITY else PhotoGeometry.STANDARD_QUALITY)
            bitmap.recycle()
            if (jpeg.size > maxBytes()) return@withContext failed(PrepareFailure.TOO_LARGE)
            PrepareOutcome.Ready(
                ChatAttachment(
                    kind = AttachmentKind.IMAGE,
                    mime = "image/jpeg",
                    size = jpeg.size.toLong(),
                    width = width,
                    height = height,
                    localFile = files.write(jpeg, "jpg"),
                ),
            )
        } catch (error: IOException) {
            AppLog.note("вложения: фото не прочиталось (${error.javaClass.simpleName})")
            failed(PrepareFailure.UNREADABLE)
        } catch (error: ImageDecoder.DecodeException) {
            AppLog.note("вложения: фото не разобрано (${error.javaClass.simpleName})")
            failed(PrepareFailure.UNREADABLE)
        }
    }

    /** Картинка превью ссылки: уменьшается при чтении, JPEG с понижением качества до предела (C-0053). */
    override suspend fun linkImage(image: ByteArray): PrepareOutcome = withContext(io) {
        try {
            val source = ImageDecoder.createSource(java.nio.ByteBuffer.wrap(image))
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val (width, height) = PhotoGeometry.fit(info.size.width, info.size.height, PhotoGeometry.LINK_SIDE)
                decoder.setTargetSize(width, height)
            }
            val width = bitmap.width
            val height = bitmap.height
            val jpeg = PhotoGeometry.LINK_QUALITIES.asSequence().map { compress(bitmap, it) }
                .firstOrNull { it.size <= PhotoGeometry.LINK_MAX_BYTES }
            bitmap.recycle()
            if (jpeg == null) return@withContext failed(PrepareFailure.TOO_LARGE)
            PrepareOutcome.Ready(
                ChatAttachment(
                    kind = AttachmentKind.IMAGE,
                    mime = "image/jpeg",
                    size = jpeg.size.toLong(),
                    width = width,
                    height = height,
                    localFile = files.write(jpeg, "jpg"),
                ),
            )
        } catch (error: IOException) {
            AppLog.note("превью ссылки: картинка не прочиталась (${error.javaClass.simpleName})")
            failed(PrepareFailure.UNREADABLE)
        } catch (error: ImageDecoder.DecodeException) {
            AppLog.note("превью ссылки: картинка не разобрана (${error.javaClass.simpleName})")
            failed(PrepareFailure.UNREADABLE)
        }
    }

    /**
     * Видео → MP4 (H.264 + AAC) в папке вложений: перекодируется, если есть перекодировщик; не получилось — копия
     * исходника, если он укладывается в предел сервера.
     */
    override suspend fun video(source: String, hd: Boolean): PrepareOutcome = withContext(io) {
        // Выбранный файл, его тип и размер.
        val uri = Uri.parse(source)
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        val size = sizeOf(uri)
        when {
            mime !in VIDEO_TYPES -> failed(PrepareFailure.UNSUPPORTED)
            size <= 0 -> failed(PrepareFailure.UNREADABLE)
            transcoder != null -> transcoded(uri, hd, transcoder, size)
            size > maxBytes() -> failed(PrepareFailure.TOO_LARGE)
            else -> copied(uri, VIDEO, MP4, size, name = null)
        }
    }

    /**
     * Перекодирует [uri] в кэше, кладёт результат в папку вложений; не получилось — исходник как есть, если он
     * не больше предела.
     */
    private suspend fun transcoded(uri: Uri, hd: Boolean, transcoder: VideoTranscoder, size: Long): PrepareOutcome {
        // Временный файл результата: удаляется после копирования в папку вложений.
        val temp = File.createTempFile("video-", ".mp4", context.cacheDir)
        try {
            // Перекодирование не вышло: исходник годится, только если он сам в пределе.
            if (!transcoder.transcode(uri, temp, hd) || temp.length() <= 0) {
                return if (size > maxBytes()) failed(PrepareFailure.TOO_LARGE) else copied(uri, VIDEO, MP4, size, null)
            }
            if (temp.length() > maxBytes()) return failed(PrepareFailure.TOO_LARGE)
            return copied(Uri.fromFile(temp), VIDEO, MP4, temp.length(), name = null)
        } finally {
            temp.delete()
        }
    }

    /** Документ → копия с исходным именем и типом. */
    override suspend fun document(source: String): PrepareOutcome = withContext(io) {
        // Выбранный файл, его размер и имя.
        val uri = Uri.parse(source)
        val size = sizeOf(uri)
        val name = displayName(uri)
        when {
            size <= 0 -> failed(PrepareFailure.UNREADABLE)
            size > maxBytes() -> failed(PrepareFailure.TOO_LARGE)
            else -> copied(uri, AttachmentKind.FILE, context.contentResolver.getType(uri) ?: OCTET_STREAM, size, name)
        }
    }

    /** Голосовое из записи: копия в папке вложений, запись удаляется. */
    override suspend fun voice(recording: File, durationMs: Int): PrepareOutcome = withContext(io) {
        try {
            // Размер записи.
            val size = recording.length()
            when {
                size <= 0 -> failed(PrepareFailure.UNREADABLE)
                size > maxBytes() -> failed(PrepareFailure.TOO_LARGE)
                else -> PrepareOutcome.Ready(
                    ChatAttachment(
                        kind = AttachmentKind.VOICE,
                        mime = "audio/mp4",
                        size = size,
                        durationMs = durationMs,
                        localFile = recording.inputStream().use { files.save(it, "m4a") },
                    ),
                )
            }
        } finally {
            recording.delete()
        }
    }

    /**
     * Видеокружок (C-0054, ADR-074): запись → квадрат [MessagesTuning.VIDEO_NOTE_SIDE] px в папке вложений с признаком
     * `videoNote`; запись и промежуточный файл удаляются.
     */
    override suspend fun videoNote(recording: File, durationMs: Int): PrepareOutcome = withContext(io) {
        // Промежуточный файл квадрата: удаляется после копирования в папку вложений.
        val temp = File.createTempFile("note-", ".mp4", context.cacheDir)
        try {
            val coder = transcoder ?: return@withContext failed(PrepareFailure.UNSUPPORTED)
            if (!coder.videoNote(Uri.fromFile(recording), temp, MessagesTuning.VIDEO_NOTE_SIDE) || temp.length() <= 0) {
                return@withContext failed(PrepareFailure.UNREADABLE)
            }
            when (val outcome = copied(Uri.fromFile(temp), VIDEO, MP4, temp.length(), name = null)) {
                is PrepareOutcome.Ready -> PrepareOutcome.Ready(
                    outcome.attachment.copy(videoNote = true, durationMs = outcome.attachment.durationMs ?: durationMs),
                )
                is PrepareOutcome.Failed -> outcome
            }
        } finally {
            temp.delete()
            recording.delete()
        }
    }

    /** Копирует [uri] в папку вложений и описывает вложение вида [kind]. */
    private fun copied(uri: Uri, kind: AttachmentKind, mime: String, size: Long, name: String?): PrepareOutcome =
        try {
            // Поток исходного файла.
            val stream = context.contentResolver.openInputStream(uri) ?: return failed(PrepareFailure.UNREADABLE)
            // Имя файла в папке вложений.
            val local = stream.use { files.save(it, name?.substringAfterLast('.', "").orEmpty(), name) }
            // Размер — по скопированному: метаданные провайдера могут отстать от файла, и сервер ждал бы недостающие
            // байты вечно («Не отправлено», 02.12).
            val copiedSize = files.file(local).length()
            if (copiedSize != size) AppLog.note("вложения: размер файла изменился при копировании")
            when {
                copiedSize <= 0 -> return failed(PrepareFailure.UNREADABLE)
                copiedSize > maxBytes() -> return failed(PrepareFailure.TOO_LARGE)
            }
            PrepareOutcome.Ready(
                ChatAttachment(
                    kind = kind,
                    mime = mime,
                    size = copiedSize,
                    name = name,
                    localFile = local,
                ).withVideoDetails(uri, kind),
            )
        } catch (error: IOException) {
            AppLog.note("вложения: файл не скопирован (${error.javaClass.simpleName})")
            failed(PrepareFailure.UNREADABLE)
        }

    /** Длительность и размер кадра видео из метаданных; у остальных видов вложение как есть. */
    private fun ChatAttachment.withVideoDetails(uri: Uri, kind: AttachmentKind): ChatAttachment {
        if (kind != AttachmentKind.VIDEO) return this
        // Чтение метаданных видео.
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            // Поворот кадра меняет ширину и высоту местами.
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            val swapped = rotation == ROTATION_QUARTER || rotation == ROTATION_THREE_QUARTERS
            copy(
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull(),
                width = if (swapped) height else width,
                height = if (swapped) width else height,
            )
        } catch (error: IllegalArgumentException) {
            AppLog.note("вложения: метаданные видео не прочитались (${error.javaClass.simpleName})")
            this
        } finally {
            retriever.release()
        }
    }

    /** Картинка [uri], уменьшенная при чтении так, чтобы большая сторона была не больше [limit]. */
    private fun decode(uri: Uri, limit: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            // Размер после уменьшения.
            val (width, height) = PhotoGeometry.fit(info.size.width, info.size.height, limit)
            decoder.setTargetSize(width, height)
        }

    /** JPEG из [bitmap] с качеством [quality] процентов. */
    private fun compress(bitmap: Bitmap, quality: Int): ByteArray {
        // Выходной поток сжатия.
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        return stream.toByteArray()
    }

    /** Размер файла [uri], байт; 0 — не известен. */
    private fun sizeOf(uri: Uri): Long =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        } ?: 0L

    /** Имя файла [uri], которое видел пользователь; `null` — не известно. */
    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    /** Отказ подготовки. */
    private fun failed(reason: PrepareFailure): PrepareOutcome = PrepareOutcome.Failed(reason)

    /** Значения подготовки. */
    private companion object {
        /** Вид «видео» (короче в местах вызова). */
        val VIDEO = AttachmentKind.VIDEO

        /** Тип MP4. */
        const val MP4 = "video/mp4"

        /** Типы видео, которые сервер узнаёт по сигнатуре как контейнер ISO BMFF. */
        val VIDEO_TYPES = setOf("video/mp4", "video/quicktime", "video/3gpp")

        /** Тип неизвестного документа. */
        const val OCTET_STREAM = "application/octet-stream"

        /** Поворот кадра на 90°. */
        const val ROTATION_QUARTER = 90

        /** Поворот кадра на 270°. */
        const val ROTATION_THREE_QUARTERS = 270
    }
}
