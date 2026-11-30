/*
 * AndroidAvatarEncoder.kt
 * Inly Android · Services · Общение · Фото профиля
 *
 * Что делает: читает выбранную картинку через BitmapFactory (с уменьшением при чтении), вырезает центральный
 * квадрат, масштабирует до 512 × 512 и сжимает в JPEG, подбирая качество, пока файл не станет ≤ 200 КБ.
 * Зачем: сервер принимает только JPEG ограниченного размера (`bad_image`, `image_too_large`); исходник фото
 * (метаданные, место съёмки) на сервер не уходит — в файле только пиксели.
 * Связи: реализует AvatarEncoder; геометрия — AvatarGeometry.
 */

package chat.inly.messenger.services.communication

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

/** Кодировщик фото профиля на Bitmap Android. */
internal class AndroidAvatarEncoder : AvatarEncoder {
    /** Кадр из [source]; любая ошибка чтения — `null`. */
    override fun encode(source: ByteArray): ByteArray? {
        // Размеры исходника без чтения пикселей.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(source, 0, source.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        // Чтение с уменьшением: не держим в памяти 12-мегапиксельный кадр целиком.
        val options = BitmapFactory.Options().apply {
            inSampleSize = AvatarGeometry.sampleSize(bounds.outWidth, bounds.outHeight)
        }
        val decoded = BitmapFactory.decodeByteArray(source, 0, source.size, options) ?: return null
        // Центральный квадрат и масштаб до стороны сервера.
        val (x, y, edge) = AvatarGeometry.centerSquare(decoded.width, decoded.height)
        val square = Bitmap.createBitmap(decoded, x, y, edge, edge)
        val scaled = Bitmap.createScaledBitmap(square, AvatarGeometry.SIDE, AvatarGeometry.SIDE, true)
        // Первое качество, при котором файл укладывается в предел.
        val jpeg = compress(scaled)
        decoded.recycle()
        if (square !== decoded) square.recycle()
        if (scaled !== square) scaled.recycle()
        return jpeg
    }

    /** JPEG с наибольшим качеством, при котором файл ≤ предела; `null` — не сжимается. */
    private fun compress(bitmap: Bitmap): ByteArray? {
        for (quality in AvatarGeometry.QUALITIES) {
            // Выходной поток и результат сжатия.
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            if (stream.size() <= AvatarGeometry.MAX_BYTES) return stream.toByteArray()
        }
        return null
    }
}
