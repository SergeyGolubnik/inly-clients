/*
 * ThumbnailDecoder.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: читает из файла вложения уменьшенную картинку для пузыря: для фото — само фото, для видео — кадр из
 * начала; сторона не больше заданной.
 * Зачем: полноразмерное фото в ленте съедает память; пузырю хватает превью, а на весь экран файл открывается заново.
 * Связи: пользуется ChatBubbleItem (в фоновом потоке).
 */

package chat.inly.messenger.features.communication.chat.views

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import chat.inly.messenger.core.logging.AppLog
import java.io.File
import java.io.IOException

/** Читает уменьшенные картинки вложений. */
internal object ThumbnailDecoder {
    /** Фото из [file], сторона не больше [maxSide] пикселей; `null` — файл не читается. */
    fun photo(file: File, maxSide: Int): Bitmap? {
        // Размеры без чтения самой картинки.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        // Во сколько раз уменьшить, чтобы сторона не превысила предел: степень двойки.
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Кадр видео из [file], сторона не больше [maxSide] пикселей; `null` — кадр не достать. */
    fun video(file: File, maxSide: Int): Bitmap? {
        // Читатель видео; закрывается всегда.
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.path)
            // Первый кадр и его уменьшенная копия.
            val frame = retriever.getFrameAtTime(0) ?: return null
            val scale = maxSide.toFloat() / maxOf(frame.width, frame.height)
            if (scale >= 1f) {
                frame
            } else {
                Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt(), (frame.height * scale).toInt(), true)
            }
        } catch (error: IOException) {
            AppLog.note("чат: кадр видео не прочитан (${error.javaClass.simpleName})")
            null
        } catch (error: IllegalArgumentException) {
            AppLog.note("чат: кадр видео не прочитан (${error.javaClass.simpleName})")
            null
        } finally {
            retriever.release()
        }
    }
}
