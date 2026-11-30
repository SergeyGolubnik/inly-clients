/*
 * VideoMediaProvider.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: поставщик «железа» видео: умеет ли этот телефон видеозвонок и создание VideoMedia для нового звонка.
 * Зачем: движок звонка не знает ни libwebrtc, ни заглушку: боевой поставщик — WebRtcVideoMediaProvider, на эмуляторе
 * со stub — заглушка со своими кадрами, в тестах — фейк.
 * Связи: создаёт ServicesGraph; пользуется CallEngineVideo.
 */

package chat.inly.messenger.services.call.video

/** Поставщик «железа» видеозвонка. */
internal interface VideoMediaProvider {
    /** Видеозвонок возможен на этом телефоне (есть камера, H.264, библиотека для процессора). */
    val isSupported: Boolean

    /** «Железо» нового звонка; [isCaller] — этот телефон звонящий. */
    fun create(isCaller: Boolean): VideoMedia
}
