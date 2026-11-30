/*
 * TelecomAudioRoute.kt
 * Inly Android · Services · Маршруты звука
 *
 * Что делает: мост к системному соединению звонка (Telecom) для смены маршрута звука.
 * Зачем: пока звонок идёт через самоуправляемый Connection, маршрутом владеет Telecom — на Samsung
 * setCommunicationDevice(динамик) отклоняется (C-0012, 18.11: «Динамик» не включался).
 * Связи: ставит TelecomBridge (:app); читает AndroidCommunicationDeviceController.
 */

package chat.inly.messenger.services.audio.route

/** Смена маршрута через соединение Telecom; `null` — соединения нет, маршрут выбирает AudioManager. */
public object TelecomAudioRoute {
    /** Просит Telecom включить маршрут [AudioEndpointKind]; `true` — просьба передана соединению. */
    @Volatile
    public var request: ((AudioEndpointKind) -> Boolean)? = null
}
