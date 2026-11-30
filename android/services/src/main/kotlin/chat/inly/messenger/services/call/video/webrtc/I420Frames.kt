/*
 * I420Frames.kt
 * Inly Android · Services · Видеозвонок · WebRTC
 *
 * Что делает: перегоняет кадры между форматами: плоскости YUV_420_888 (CameraX и MediaCodec) ↔ `JavaI420Buffer`
 * libwebrtc.
 * Зачем: у плоскостей свои шаги (stride) и шаг пикселя (NV12 даёт `pixelStride = 2`); копируется по строкам, а
 * кадр декодера берётся по рамке обрезки (декодер выравнивает высоту до 16).
 * Связи: пользуются CameraXFrameSource, MediaCodecRelayEncoder, MediaCodecRelayDecoder и заглушка видео.
 */

package chat.inly.messenger.services.call.video.webrtc

import org.webrtc.JavaI420Buffer
import org.webrtc.VideoFrame
import java.nio.ByteBuffer

/** Преобразования кадров. */
internal object I420Frames {
    /** Делитель цветных плоскостей: цвет в половинном разрешении. */
    private const val CHROMA = 2

    /**
     * Буфер I420 из плоскостей [y], [u], [v] кадра [width]×[height]; рамка обрезки начинается в ([left], [top]) —
     * чётные числа. Копия: исходные плоскости можно закрывать.
     */
    fun fromPlanes(
        y: YuvPlane,
        u: YuvPlane,
        v: YuvPlane,
        width: Int,
        height: Int,
        left: Int = 0,
        top: Int = 0,
    ): JavaI420Buffer {
        // Буфер нужного размера.
        val buffer = JavaI420Buffer.allocate(width, height)
        copy(y, buffer.dataY, buffer.strideY, width, height, left, top)
        copy(u, buffer.dataU, buffer.strideU, (width + 1) / CHROMA, (height + 1) / CHROMA, left / CHROMA, top / CHROMA)
        copy(v, buffer.dataV, buffer.strideV, (width + 1) / CHROMA, (height + 1) / CHROMA, left / CHROMA, top / CHROMA)
        return buffer
    }

    /** Записывает кадр [frame] в плоскости [y], [u], [v] (вход кодера). */
    fun intoPlanes(frame: VideoFrame.I420Buffer, y: YuvPlane, u: YuvPlane, v: YuvPlane) {
        paste(frame.dataY, frame.strideY, y, frame.width, frame.height)
        paste(frame.dataU, frame.strideU, u, (frame.width + 1) / CHROMA, (frame.height + 1) / CHROMA)
        paste(frame.dataV, frame.strideV, v, (frame.width + 1) / CHROMA, (frame.height + 1) / CHROMA)
    }

    /** Копирует плоскость [source] в плотную плоскость [target]. */
    private fun copy(
        source: YuvPlane,
        target: ByteBuffer,
        targetStride: Int,
        width: Int,
        height: Int,
        left: Int = 0,
        top: Int = 0,
    ) {
        // Свои копии позиции: чужие читатели буфера не мешают.
        val src = source.buffer.duplicate()
        val dst = target.duplicate()
        for (row in 0 until height) {
            // Начало строки в плоскости.
            val rowStart = (row + top) * source.rowStride + left * source.pixelStride
            for (col in 0 until width) {
                // Позиция байта в плоскости.
                val at = rowStart + col * source.pixelStride
                if (at < src.limit()) dst.put(row * targetStride + col, src.get(at))
            }
        }
    }

    /** Копирует плотную плоскость [source] в плоскость [target] со своими шагами. */
    private fun paste(source: ByteBuffer, sourceStride: Int, target: YuvPlane, width: Int, height: Int) {
        // Копия буфера: позиция чтения своя.
        val src = source.duplicate()
        // Копия буфера: позиция записи своя.
        val dst = target.buffer.duplicate()
        for (row in 0 until height) {
            // Начало строки в плоскости.
            val rowStart = row * target.rowStride
            for (col in 0 until width) {
                // Позиция байта в плоскости.
                val at = rowStart + col * target.pixelStride
                if (at < dst.limit()) dst.put(at, src.get(row * sourceStride + col))
            }
        }
    }
}
