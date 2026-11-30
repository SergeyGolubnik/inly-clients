/*
 * AndroidAudioFocusController.kt
 * Inly Android · Services · Звук
 *
 * Что делает: просит у Android фокус звука на время разговора, возвращает его и сообщает о потере.
 * Зачем: фокус «на время» ставит чужую музыку на паузу и возвращает её после разговора; потеря фокуса — это
 * звонок или другое приложение, забравшее звук, и разговор тогда завершается. Приглушение под короткое
 * уведомление потерей не считается.
 * Связи: реализует AudioFocusController; пользуется LiveAudioPipeline. Проверяется тестом на устройстве
 * (AndroidAudioFocusControllerTest). Аналог на iOS — `setActive` и уведомления о прерывании аудиосессии.
 */

package chat.inly.messenger.services.audio

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Фокус звука через `AudioManager`.
 *
 * @property audioManager системная служба звука.
 */
internal class AndroidAudioFocusController(private val audioManager: AudioManager) : AudioFocusController {
    /** Потери фокуса; без подписчика не копятся, подряд идущие схлопываются в одну. */
    private val lossFlow =
        MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Слушатель системы: потерей считаются окончательная и временная, приглушение — нет. */
    private val listener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            lossFlow.tryEmit(Unit)
        }
    }

    /** Просьба о фокусе: разговорная речь, «на время» — чужая музыка после разговора продолжится сама. */
    private val request: AudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        .setOnAudioFocusChangeListener(listener, Handler(Looper.getMainLooper()))
        .build()

    /** Потери фокуса. */
    override val losses: Flow<Unit> = lossFlow.asSharedFlow()

    /** Просит фокус; ответ системы читается сразу — отложенный фокус приложению не нужен. */
    override fun request(): Boolean =
        audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    /** Возвращает фокус. */
    override fun abandon() {
        audioManager.abandonAudioFocusRequest(request)
    }
}
