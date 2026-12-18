/*
 * GroupCallAudio.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: выбирает владельца аудиорежима до подключения комнаты LiveKit.
 * Зачем: AudioSwitch восстанавливает режим, который прочитал при старте, даже если звон уже окончен (ERR-0204).
 * Связи: GroupCallManager, GroupCallRinger, TelecomCallSystem.
 */

package chat.inly.messenger.services.groupcall

import android.media.AudioManager
import io.livekit.android.AudioOptions
import io.livekit.android.LiveKitOverrides
import io.livekit.android.audio.NoAudioHandler

/** При занятом режиме не перехватываем фокус и маршрут. Захват и воспроизведение остаются у WebRTC. */
internal fun groupCallAudio(incomingTelecom: Boolean, mode: Int): LiveKitOverrides =
    if (incomingTelecom || mode != AudioManager.MODE_NORMAL) {
        LiveKitOverrides(
            audioOptions = AudioOptions(audioHandler = NoAudioHandler(), disableCommunicationModeWorkaround = true),
        )
    } else {
        LiveKitOverrides()
    }
