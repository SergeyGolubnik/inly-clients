/*
 * GroupCallAudio.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: настраивает аудиорежим и фабрику WebRTC для каждой комнаты LiveKit.
 * Зачем: AudioSwitch восстанавливает режим, который прочитал при старте, даже если звон уже окончен (ERR-0204).
 * Связи: GroupCallManager, GroupCallRinger, TelecomCallSystem.
 */

package chat.inly.messenger.services.groupcall

import android.media.AudioManager
import io.livekit.android.AudioOptions
import io.livekit.android.LiveKitOverrides
import io.livekit.android.audio.NoAudioHandler
import livekit.org.webrtc.PeerConnectionFactory
import java.nio.ByteBuffer

/** При занятом режиме не перехватываем фокус и маршрут. Захват и воспроизведение остаются у WebRTC. */
internal fun groupCallOverrides(incomingTelecom: Boolean, mode: Int, valid: () -> Boolean): LiveKitOverrides {
    // Только Telecom или занятый аудиорежим требуют отключить AudioSwitch.
    val systemAudio = incomingTelecom || mode != AudioManager.MODE_NORMAL
    // Обработчик привязан к модулю записи одной комнаты до появления первой дорожки.
    val audio = AudioOptions(
        audioHandler = if (systemAudio) NoAudioHandler() else null,
        disableCommunicationModeWorkaround = systemAudio,
        javaAudioDeviceModuleCustomizer = { builder ->
            builder.setAudioBufferCallback { buffer, _, _, _, _, _ ->
                if (!valid()) silence(buffer)
                // Как у штатного AudioBufferCallbackDispatcher без подмены времени захвата.
                0L
            }
        },
    )
    return LiveKitOverrides(
        audioOptions = audio,
        // ERR-0249: при повторном входе общий NetworkMonitor вызывает JNI по недействительному адресу.
        // Исключаем эту регистрацию только у LiveKit. У звонков 1:1 своя фабрика org.webrtc.
        peerConnectionFactoryOptions = PeerConnectionFactory.Options().apply { disableNetworkMonitor = true },
    )
}

/** WebRTC читает прямой PCM16-буфер с начала. Стираем весь блок без сдвига позиции и выделений. */
internal fun silence(buffer: ByteBuffer) {
    // Сначала целые слова, затем остаток в конце буфера.
    var i = 0
    while (i <= buffer.limit() - Long.SIZE_BYTES) {
        buffer.putLong(i, 0L)
        i += Long.SIZE_BYTES
    }
    while (i < buffer.limit()) buffer.put(i++, 0)
}
