/*
 * LiveAudioRoute.kt
 * Inly Android · Services · Звук
 *
 * Что делает: описывает маршрут разговора: куда играет ответ, с какого микрофона идёт запись и какая гарнитура
 * подключена.
 * Зачем: маршрут — одно значение: его выбирает LiveAudioRouter, сравнивает и показывает LiveAudioPipeline.
 * Связи: создаёт LiveAudioRouter; в состояние конвейера переводит [toState].
 */

package chat.inly.messenger.services.audio

import chat.inly.messenger.services.audio.route.AudioEndpoint
import chat.inly.messenger.services.audio.route.AudioHeadset

/**
 * Маршрут разговора.
 *
 * @property output выход — устройство связи: выход гарнитуры или громкий динамик телефона.
 * @property input микрофон, который идёт за этим выходом; `null` — система не назвала встроенный микрофон.
 * @property headset подключённая гарнитура с микрофоном, даже если маршрут идёт мимо неё; `null` — её нет.
 */
internal data class LiveAudioRoute(
    val output: AudioEndpoint,
    val input: AudioEndpoint?,
    val headset: AudioHeadset?,
) {
    /** Состояние идущего разговора на этом маршруте. */
    fun toState(): AudioPipelineState = AudioPipelineState(
        isRunning = true,
        input = input,
        output = output,
        headset = headset,
    )
}
