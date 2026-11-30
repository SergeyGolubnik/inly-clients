/*
 * JpegDownscaler.kt
 * Inly Android · Services · Камера
 *
 * Что делает: поворачивает кадр камеры как надо, уменьшает его до длинной стороны правил разговора и сжимает в JPEG.
 * Зачем: модель получает маленький снимок (экономный режим — 768 px, качество 55): каждый следующий ход
 * оплачивается вместе с ним.
 * Связи: читает PhoneCameraSource; правила — ImagePolicy. Аналог на iOS — JPEGDownscaler.swift.
 */

package chat.inly.messenger.services.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import java.io.ByteArrayOutputStream

/** Поворот, уменьшение и сжатие кадра. */
internal object JpegDownscaler {
    /** Кадр [bitmap], повёрнутый на [rotationDegrees] и уменьшенный по [policy], в JPEG. */
    fun encode(bitmap: Bitmap, rotationDegrees: Int, policy: ImagePolicy): ByteArray {
        // Во сколько раз уменьшить: больше 1 не бывает, кадр не растягивается.
        val scale = scaleFor(bitmap.width, bitmap.height, policy.maxDimension)
        // Поворот и масштаб одним преобразованием.
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotationDegrees.toFloat())
        }
        // Готовый кадр; без поворота и масштаба — тот же объект.
        val prepared = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        // Буфер JPEG.
        val output = ByteArrayOutputStream()
        prepared.compress(Bitmap.CompressFormat.JPEG, policy.quality, output)
        if (prepared !== bitmap) prepared.recycle()
        return output.toByteArray()
    }

    /** Масштаб кадра [width]×[height] под длинную сторону [maxDimension]: 1 — кадр уже не больше. */
    fun scaleFor(width: Int, height: Int, maxDimension: Int): Float {
        // Длинная сторона кадра.
        val longest = maxOf(width, height)
        return if (longest <= maxDimension || longest <= 0) 1f else maxDimension.toFloat() / longest
    }
}
