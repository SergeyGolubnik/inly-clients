/*
 * AndroidVoicePlayer.kt
 * Inly Android · Services · Сообщения · Голос
 *
 * Что делает: проигрывает голосовое через MediaPlayer: один плеер на приложение, позиция обновляется раз в 100 мс,
 * скорость 1× / 1,5× / 2× через PlaybackParams; на время проигрывания берёт кратковременный аудиофокус.
 * Зачем: не пересекаться с музыкой и подкастами, но и не глушить их надолго.
 * Связи: реализует VoicePlayer; проверяется на эмуляторе.
 */

package chat.inly.messenger.services.messages.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/**
 * Плеер голосовых на Android.
 *
 * @property context контекст приложения: аудиофокус.
 * @property scope область приложения на главном диспетчере: в ней обновляется позиция.
 */
internal class AndroidVoicePlayer(
    private val context: Context,
    private val scope: CoroutineScope,
) : VoicePlayer {
    /** Состояние проигрывания. */
    private val _state = MutableStateFlow(VoicePlayback())

    /** Состояние проигрывания только для чтения. */
    override val state: StateFlow<VoicePlayback> = _state.asStateFlow()

    /** Плеер; `null` — ничего не загружено. */
    private var player: MediaPlayer? = null

    /** Обновление позиции. */
    private var ticker: Job? = null

    /** Запрос аудиофокуса, пока играет. */
    private var focus: AudioFocusRequest? = null

    /** Новое сообщение — начать с начала; то же — пауза или продолжение. */
    override fun toggle(messageId: String, file: File) {
        if (_state.value.messageId == messageId && player != null) {
            if (_state.value.isPlaying) pause() else resume()
            return
        }
        start(messageId, file)
    }

    /** Перемотка. */
    override fun seek(positionMs: Int) {
        player?.seekTo(positionMs)
        _state.value = _state.value.copy(positionMs = positionMs)
    }

    /** Скорость по кругу. */
    override fun cycleSpeed() {
        // Следующая скорость по кругу.
        val next = when (_state.value.speed) {
            SPEED_NORMAL -> SPEED_FAST
            SPEED_FAST -> SPEED_FASTEST
            else -> SPEED_NORMAL
        }
        _state.value = _state.value.copy(speed = next)
        if (_state.value.isPlaying) applySpeed(next)
    }

    /** Остановка и освобождение. */
    override fun stop() {
        ticker?.cancel()
        ticker = null
        player?.release()
        player = null
        abandonFocus()
        _state.value = VoicePlayback(speed = _state.value.speed)
    }

    /** Загружает файл и начинает проигрывать. */
    private fun start(messageId: String, file: File) {
        stop()
        // Новый плеер на этот файл.
        val next = MediaPlayer()
        try {
            next.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            next.setDataSource(file.absolutePath)
            next.prepare()
            next.setOnCompletionListener { finished() }
            player = next
            _state.value = VoicePlayback(messageId = messageId, durationMs = next.duration, speed = _state.value.speed)
            requestFocus()
            resume()
        } catch (error: IOException) {
            AppLog.note("голосовое: файл не проигрывается (${error.javaClass.simpleName})")
            next.release()
            player = null
        } catch (error: IllegalStateException) {
            AppLog.note("голосовое: плеер отказал (${error.javaClass.simpleName})")
            next.release()
            player = null
        }
    }

    /** Продолжает проигрывание с текущей скоростью. */
    private fun resume() {
        // Загруженный плеер.
        val active = player ?: return
        applySpeed(_state.value.speed)
        active.start()
        _state.value = _state.value.copy(isPlaying = true)
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                delay(TICK_MILLIS)
                // Плеер, который ещё играет.
                val playing = player ?: break
                _state.value = _state.value.copy(positionMs = playing.currentPosition)
            }
        }
    }

    /** Пауза. */
    private fun pause() {
        player?.pause()
        ticker?.cancel()
        _state.value = _state.value.copy(isPlaying = false)
    }

    /** Файл доигран: позиция в начало, плеер остаётся для повтора. */
    private fun finished() {
        ticker?.cancel()
        player?.seekTo(0)
        abandonFocus()
        _state.value = _state.value.copy(isPlaying = false, positionMs = 0)
    }

    /** Скорость плеера. */
    private fun applySpeed(speed: Float) {
        // Загруженный плеер.
        val active = player ?: return
        try {
            active.playbackParams = active.playbackParams.setSpeed(speed)
        } catch (error: IllegalArgumentException) {
            AppLog.note("голосовое: скорость не поддерживается (${error.javaClass.simpleName})")
        }
    }

    /** Кратковременный аудиофокус на время проигрывания. */
    private fun requestFocus() {
        // Запрос фокуса для речи.
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setOnAudioFocusChangeListener { change -> if (change < 0) pause() }
            .build()
        focus = request
        context.getSystemService(AudioManager::class.java).requestAudioFocus(request)
    }

    /** Отдаёт аудиофокус. */
    private fun abandonFocus() {
        focus?.let { context.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
    }

    /** Значения проигрывания. */
    private companion object {
        /** Обычная скорость. */
        const val SPEED_NORMAL = 1f

        /** Быстрее в полтора раза. */
        const val SPEED_FAST = 1.5f

        /** Быстрее вдвое. */
        const val SPEED_FASTEST = 2f

        /** Период обновления позиции, мс. */
        const val TICK_MILLIS = 100L
    }
}
