/*
 * InlyVideoNotePlayback.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: проигрывание одного видеокружка в ленте (C-0054): MediaPlayer создаётся по касанию на поверхности
 * TextureView, стартует после подготовки, пауза и продолжение, место для кольца; конец, ошибка, другой кружок или уход
 * из ленты — всё освобождается. Играет один кружок.
 * Зачем: ошибка плеера не должна вызывать методы плеера в состоянии ошибки — прежний вариант зацикливал ошибки -38
 * (seekTo в onError, C-0054); проигрыватель на каждый кружок заранее держал кодеки.
 * Связи: пользуется InlyVideoNoteBubble.
 */

package chat.inly.messenger.designsystem.components.communication

import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Surface
import androidx.compose.runtime.mutableStateOf
import java.io.File

/**
 * Остановка кружка, который играет сейчас (C-0054): новый старт останавливает прежний, поэтому звук в ленте один.
 * Только главный поток.
 */
private var stopPlayingNote: (() -> Unit)? = null

/**
 * Проигрывание одного кружка: проигрыватель создаётся по касанию, когда у TextureView появилась поверхность, и
 * освобождается в конце, при ошибке, при старте другого кружка и при уходе из ленты.
 *
 * @property file файл кружка на телефоне.
 */
internal class InlyVideoNotePlayback(private val file: File) {
    /** Кадр проигрывания показан (вместо миниатюры). */
    val started = mutableStateOf(false)

    /** Звук идёт (не пауза). */
    val playing = mutableStateOf(false)

    /** Доля проигранного, 0…1. */
    val progress = mutableStateOf(0f)

    /** Проигрыватель; `null` — ещё не создан или уже освобождён. */
    private var player: MediaPlayer? = null

    /** Подготовлен: можно спрашивать место и длительность. */
    private var prepared = false

    /** Поверхность кадра. */
    private var surface: Surface? = null

    /** Касание круга с готовым файлом: старт, пауза или продолжение. */
    fun toggle() {
        // Проигрыватель сейчас (до поверхности его нет).
        val current = player
        when {
            !started.value -> {
                stopPlayingNote?.invoke()
                stopPlayingNote = ::stop
                started.value = true
            }
            current == null || !prepared -> Unit
            playing.value -> {
                current.pause()
                playing.value = false
            }
            else -> {
                current.start()
                playing.value = true
            }
        }
    }

    /** Поверхность TextureView готова: проигрыватель создаётся и стартует после подготовки. */
    fun attach(texture: SurfaceTexture) {
        if (player != null) return
        // Поверхность кадра для проигрывателя.
        val created = Surface(texture)
        surface = created
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build(),
                )
                setSurface(created)
                setOnPreparedListener { ready ->
                    prepared = true
                    ready.start()
                    playing.value = true
                }
                setOnCompletionListener { stop() }
                setOnErrorListener { _, _, _ ->
                    // Ошибка: только освобождение — вызовы в состоянии ошибки зацикливали ошибки (C-0054).
                    stop()
                    true
                }
                setDataSource(file.path)
                prepareAsync()
            }
        }.getOrNull()
        if (player == null) stop()
    }

    /** Место проигрывания для кольца; не подготовлен — прежнее. */
    fun tick() {
        // Проигрыватель сейчас.
        val current = player ?: return
        if (!prepared || !playing.value) return
        // Длительность файла, мс.
        val length = runCatching { current.duration }.getOrDefault(0)
        if (length > 0) progress.value = (current.currentPosition.toFloat() / length).coerceIn(0f, 1f)
    }

    /** Конец, ошибка, другой кружок или уход из ленты: всё освобождается, снова миниатюра. */
    fun stop() {
        player?.release()
        player = null
        prepared = false
        surface?.release()
        surface = null
        started.value = false
        playing.value = false
        progress.value = 0f
        if (stopPlayingNote == ::stop) stopPlayingNote = null
    }
}
