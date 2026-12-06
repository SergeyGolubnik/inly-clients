/*
 * Media3VideoTranscoder.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: перекодирует видео библиотекой Media3 Transformer: H.264 + AAC в MP4, короткая сторона уменьшается до
 * 720 px (HD — до 1080 px), но не увеличивается; битрейт ограничен, чтобы минута видео укладывалась в предел
 * сервера.
 * Зачем: см. VideoTranscoder; Transformer работает с главного потока (у него свой Looper) и кодирует аппаратным
 * кодеком телефона.
 * Связи: реализует VideoTranscoder; создаёт MessagesGraph; размер кадра исходника — MediaMetadataRetriever.
 */

package chat.inly.messenger.services.messages

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/**
 * Перекодирование через Media3 Transformer.
 *
 * @property context контекст приложения.
 * @property main главный диспетчер: Transformer создаётся и запускается на потоке с Looper.
 * @property io диспетчер ввода-вывода: чтение размера кадра исходника.
 */
@OptIn(UnstableApi::class) // Transformer в Media3 помечен нестабильным API, версия закреплена в каталоге
internal class Media3VideoTranscoder(
    private val context: Context,
    private val main: CoroutineDispatcher,
    private val io: CoroutineDispatcher,
) : VideoTranscoder {
    /** Перекодирует [source] в [output]; ошибка кодека или формата — `false` с записью в журнал. */
    override suspend fun transcode(source: Uri, output: File, hd: Boolean): Boolean {
        // Короткая сторона кадра исходника: масштаб нужен, только если исходник крупнее цели.
        val shortSide = withContext(io) { shortSideOf(source) }
        val target = if (hd) HD_SHORT_SIDE else STANDARD_SHORT_SIDE
        // Масштаб только вниз: меньший кадр не растягивается.
        val scaleTo = if (shortSide != null && shortSide > target) target else null
        // Масштаб кадра, если нужен.
        val effects = listOfNotNull<Effect>(scaleTo?.let(Presentation::createForShortSide))
        return withContext(main) { run(source, output, effects, if (hd) HD_BITRATE else STANDARD_BITRATE) }
    }

    /** Кружок: квадрат [side] по центру (лишнее обрезается), битрейт [NOTE_BITRATE]. */
    override suspend fun videoNote(source: Uri, output: File, side: Int): Boolean {
        val square = Presentation.createForWidthAndHeight(side, side, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
        return withContext(main) { run(source, output, listOf(square), NOTE_BITRATE) }
    }

    /** Запускает Transformer с эффектами [effects] и битрейтом [bitrate]; отмена корутины отменяет перекодирование. */
    private suspend fun run(source: Uri, output: File, effects: List<Effect>, bitrate: Int): Boolean =
        suspendCancellableCoroutine { continuation ->
            // Исходник с эффектами.
            val item = EditedMediaItem.Builder(MediaItem.fromUri(source))
                .setEffects(Effects(emptyList(), effects))
                .build()
            // Кодировщик с ограниченным битрейтом.
            val encoder = DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder().setBitrate(bitrate).build(),
                )
                .build()
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoder)
                .addListener(
                    object : Transformer.Listener {
                        /** Файл записан. */
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (continuation.isActive) continuation.resume(true)
                        }

                        /** Перекодирование сорвалось. */
                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            AppLog.note("вложения: видео не перекодировано (${exportException.errorCodeName})")
                            if (continuation.isActive) continuation.resume(false)
                        }
                    },
                )
                .build()
            continuation.invokeOnCancellation { transformer.cancel() }
            transformer.start(item, output.path)
        }

    /** Короткая сторона кадра видео [uri] с учётом поворота; `null` — не прочиталась. */
    private fun shortSideOf(uri: Uri): Int? {
        // Чтение метаданных видео.
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            // Ширина кадра без учёта поворота.
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            // Высота кадра.
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            if (width == null || height == null) null else minOf(width, height)
        } catch (error: IllegalArgumentException) {
            AppLog.note("вложения: размер кадра видео не прочитался (${error.javaClass.simpleName})")
            null
        } finally {
            retriever.release()
        }
    }

    /** Значения перекодирования. */
    private companion object {
        /** Короткая сторона обычного видео, px (как «среднее качество» iOS, но не ниже 720p). */
        const val STANDARD_SHORT_SIDE = 720

        /** Короткая сторона «HD», px. */
        const val HD_SHORT_SIDE = 1080

        /** Битрейт обычного видео, бит/с: ≈ 80 секунд в пределе 25 МБ. */
        const val STANDARD_BITRATE = 2_500_000

        /** Битрейт «HD», бит/с: ≈ 40 секунд в пределе 25 МБ. */
        const val HD_BITRATE = 5_000_000

        /** Битрейт кружка, бит/с: минута ≈ 7,5 МБ (ADR-074). */
        const val NOTE_BITRATE = 1_000_000
    }
}
