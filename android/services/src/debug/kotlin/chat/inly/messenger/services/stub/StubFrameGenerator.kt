/*
 * StubFrameGenerator.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: рисует живые кадры вместо камеры и собеседника — цветной фон с бегущей полосой и яркой меткой — и
 * отдаёт их в `VideoSink` десять раз в секунду.
 * Зачем: на эмуляторе нет второго телефона, а камера нестабильна для снимков экрана; кадры идут настоящим путём
 * отрисовки (`SurfaceViewRenderer`, `JavaI420Buffer`), проверяется всё, кроме камеры и сети.
 * Связи: создаёт StubVideoMedia; кадры принимает WebRtcVideoSurface.
 */

package chat.inly.messenger.services.stub

import org.webrtc.JavaI420Buffer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Источник кадров-заглушек.
 *
 * @property sink куда идут кадры.
 * @property chromaU цвет фона: плоскость U (0…255).
 * @property chromaV цвет фона: плоскость V (0…255).
 */
internal class StubFrameGenerator(private val sink: VideoSink, private val chromaU: Int, private val chromaV: Int) {
    /** Поток кадров. */
    private val timer = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "stub-video-frames").apply { isDaemon = true }
    }

    /** Запущенная отправка; `null` — не запущена. */
    private var job: ScheduledFuture<*>? = null

    /** Номер кадра: двигает полосу. */
    private var tick = 0

    /** Запускает кадры. */
    @Synchronized
    fun start() {
        if (job != null) return
        job = timer.scheduleAtFixedRate({ push() }, 0, FRAME_MILLIS, TimeUnit.MILLISECONDS)
    }

    /** Останавливает кадры. */
    @Synchronized
    fun stop() {
        job?.cancel(false)
        job = null
    }

    /** Останавливает кадры и поток. */
    fun release() {
        stop()
        timer.shutdown()
    }

    /** Один кадр: фон, полоса по ширине и метка по диагонали. */
    private fun push() {
        // Буфер кадра и положение полосы.
        val buffer = JavaI420Buffer.allocate(WIDTH, HEIGHT)
        val band = tick * BAND_STEP % WIDTH
        tick += 1
        for (row in 0 until HEIGHT) {
            for (col in 0 until WIDTH) {
                // Фон светлеет вниз; полоса и метка — ярче.
                val inBand = (col - band + WIDTH) % WIDTH < BAND_WIDTH
                val mark = row in MARK_RANGE && col in MARK_RANGE
                val luma = if (mark) MARK_LUMA else if (inBand) BAND_LUMA else BASE_LUMA + row / ROW_SHADE
                buffer.dataY.put(row * buffer.strideY + col, luma.toByte())
            }
        }
        for (row in 0 until HEIGHT / 2) {
            for (col in 0 until WIDTH / 2) {
                buffer.dataU.put(row * buffer.strideU + col, chromaU.toByte())
                buffer.dataV.put(row * buffer.strideV + col, chromaV.toByte())
            }
        }
        // Кадр видео.
        val frame = VideoFrame(buffer, 0, System.nanoTime())
        try {
            sink.onFrame(frame)
        } finally {
            frame.release()
        }
    }

    /** Числа кадра. */
    private companion object {
        /** Ширина кадра. */
        const val WIDTH = 320

        /** Высота кадра. */
        const val HEIGHT = 240

        /** Период кадров, мс (10 кадров в секунду). */
        const val FRAME_MILLIS = 100L

        /** На сколько пикселей полоса сдвигается за кадр. */
        const val BAND_STEP = 8

        /** Ширина полосы. */
        const val BAND_WIDTH = 24

        /** Через сколько строк фон светлеет на единицу. */
        const val ROW_SHADE = 4

        /** Яркость фона вверху. */
        const val BASE_LUMA = 70

        /** Яркость полосы. */
        const val BAND_LUMA = 150

        /** Яркость метки. */
        const val MARK_LUMA = 235

        /** Рамка метки (строки и столбцы). */
        val MARK_RANGE = 20..60
    }
}
