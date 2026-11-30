/*
 * AudioHeadset.kt
 * Inly Android · Services · Маршруты звука
 *
 * Что делает: описывает гарнитуру как пару точек — куда играть и откуда слушать.
 * Зачем: система показывает наушники и их микрофон двумя отдельными устройствами, а приложению нужна пара.
 * Связи: собирает AudioRouteSelector; используют AudioRouting и проба «Два потока».
 */

package chat.inly.messenger.services.audio.route

/**
 * Гарнитура с микрофоном.
 *
 * @property output выход гарнитуры; его делают устройством связи.
 * @property input микрофон гарнитуры.
 */
public data class AudioHeadset(val output: AudioEndpoint, val input: AudioEndpoint)
