/*
 * InlyConnection.kt
 * Inly Android · App · Звонки
 *
 * Что делает: одно системное соединение звонка (самоуправляемое): имя собеседника, звонит или вызывает; события
 * системы — «Ответить», «Завершить» / «Отклонить», удержание — передаёт движку; состояния «идёт», «на удержании»,
 * «закончен» принимает от движка.
 * Зачем: гарнитура, Bluetooth-кнопка и входящий сотовый работают со звонком как с телефонным.
 * Связи: создаёт InlyConnectionService; общее состояние — TelecomBridge; слушатель — CallSystemListener (:services).
 */

package chat.inly.messenger.app.call

import android.net.Uri
import android.telecom.CallAudioState
import android.telecom.Connection
import android.telecom.DisconnectCause
import android.telecom.TelecomManager
import chat.inly.messenger.services.audio.route.AudioEndpointKind

/**
 * Соединение звонка [key].
 *
 * @property key ключ звонка: id звонка на сервере (входящий) или случайный (исходящий).
 */
internal class InlyConnection(val key: String) : Connection() {
    /** Настраивает соединение: самоуправляемое, голосовое, с именем собеседника [name]; [ringing] — входящий звонит. */
    fun setup(name: String, address: Uri, ringing: Boolean) {
        connectionProperties = PROPERTY_SELF_MANAGED
        connectionCapabilities = CAPABILITY_HOLD or CAPABILITY_SUPPORT_HOLD
        audioModeIsVoip = true
        setAddress(address, TelecomManager.PRESENTATION_ALLOWED)
        setCallerDisplayName(name, TelecomManager.PRESENTATION_ALLOWED)
        if (ringing) setRinging() else setDialing()
    }

    /** Применяет состояние, о котором движок сообщил до создания соединения. */
    fun apply(state: TelecomBridge.PendingState) {
        when (state) {
            TelecomBridge.PendingState.Ringing -> Unit // setup уже вызвал setRinging
            TelecomBridge.PendingState.Active -> setActive()
            TelecomBridge.PendingState.OnHold -> setOnHold()
            is TelecomBridge.PendingState.Ended -> {
                setDisconnected(DisconnectCause(state.cause))
                destroy()
            }
        }
    }

    /** Маршрут звука [kind] через Telecom; `false` — такого маршрута у Telecom нет (выберет AudioManager). */
    // requestCallEndpointChange (API 34) требует CallEndpoint; setAudioRoute работает на всех версиях.
    @Suppress("DEPRECATION")
    fun route(kind: AudioEndpointKind): Boolean {
        val route = when (kind) {
            AudioEndpointKind.BUILTIN_SPEAKER -> CallAudioState.ROUTE_SPEAKER
            AudioEndpointKind.BUILTIN_EARPIECE -> CallAudioState.ROUTE_EARPIECE
            AudioEndpointKind.BLUETOOTH_SCO -> CallAudioState.ROUTE_BLUETOOTH
            AudioEndpointKind.WIRED_HEADSET -> CallAudioState.ROUTE_WIRED_HEADSET
            else -> return false
        }
        setAudioRoute(route)
        return true
    }

    /** «Ответить» в системе. */
    override fun onAnswer() {
        TelecomBridge.listenerFor(key)?.onAnswer(key)
    }

    /** «Ответить» с видео — тот же ответ: камеру включает движок звонка по `incoming.video` (этап G). */
    override fun onAnswer(videoState: Int) {
        onAnswer()
    }

    /** «Отклонить» входящий. */
    override fun onReject() {
        TelecomBridge.listenerFor(key)?.onDisconnect(key)
    }

    /** «Завершить» (гарнитура, Bluetooth-кнопка). */
    override fun onDisconnect() {
        TelecomBridge.listenerFor(key)?.onDisconnect(key)
    }

    /** Система поставила звонок на удержание (входящий сотовый). */
    override fun onHold() {
        setOnHold()
        TelecomBridge.listenerFor(key)?.onHold(key, true)
    }

    /** Система сняла звонок с удержания. */
    override fun onUnhold() {
        setActive()
        TelecomBridge.listenerFor(key)?.onHold(key, false)
    }
}
