/*
 * AudioPipelineState.kt
 * Inly Android · Services · Звук
 *
 * Что делает: описывает состояние звука разговора: запущен ли он, откуда пишет, куда играет и есть ли гарнитура.
 * Зачем: экран показывает настоящий маршрут, а движок решает, что сообщить собеседнику. Названия устройств для
 * экрана собирает его Display-файл по виду точки.
 * Связи: отдаёт AudioPipeline.state; собирает LiveAudioRoute. Аналог на iOS — @Published-поля
 * LiveAudioPipeline.
 */

package chat.inly.messenger.services.audio

import chat.inly.messenger.services.audio.route.AudioEndpoint
import chat.inly.messenger.services.audio.route.AudioHeadset

/**
 * Состояние звука разговора.
 *
 * @property isRunning звук запущен: идёт звонок.
 * @property input микрофон, с которого идёт запись; `null` — звук не запущен или микрофон не определён.
 * @property output выход, который система подтвердила как устройство связи; `null` — звук не запущен.
 * @property headset подключённая гарнитура с микрофоном, даже если разговор идёт мимо неё; `null` — её нет.
 */
internal data class AudioPipelineState(
    val isRunning: Boolean = false,
    val input: AudioEndpoint? = null,
    val output: AudioEndpoint? = null,
    val headset: AudioHeadset? = null,
)
