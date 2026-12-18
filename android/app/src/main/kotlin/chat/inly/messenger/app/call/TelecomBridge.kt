/*
 * TelecomBridge.kt
 * Inly Android · App · Звонки
 *
 * Что делает: общая точка между системным звонком и ConnectionService — слушатель событий движка, живые соединения по
 * ключу звонка и последнее состояние, о котором движок успел сообщить до создания соединения.
 * Зачем: `placeCall` и `addNewIncomingCall` асинхронны: система создаёт соединение позже; если движок за это время
 * ответил или положил трубку, соединение должно сразу прийти в нужное состояние, а не остаться на «вызове» навсегда.
 * Связи: пользуются TelecomCallSystem, InlyConnectionService, InlyConnection; слушатель — CallSystemListener
 * (:services).
 */

package chat.inly.messenger.app.call

import android.telecom.Connection
import chat.inly.messenger.services.audio.route.AudioEndpointKind
import chat.inly.messenger.services.audio.route.TelecomAudioRoute
import chat.inly.messenger.services.call.CallSystemListener
import java.util.concurrent.ConcurrentHashMap

/** Общее состояние системного звонка. */
internal object TelecomBridge {
    /** Слушатель событий системы: движок звонков. */
    @Volatile
    var listener: CallSystemListener? = null

    /** Слушатель групповых звонков (C-0071): ключи с [GROUP_PREFIX]. */
    @Volatile
    var groupListener: CallSystemListener? = null

    /** Начало ключа группового звонка в Telecom. */
    const val GROUP_PREFIX = "gc:"

    /** Слушатель вызова [key]: групповой — свой, остальные — движку 1:1. */
    fun listenerFor(key: String): CallSystemListener? = if (key.startsWith(GROUP_PREFIX)) groupListener else listener

    /** Живые соединения по ключу звонка. */
    val connections: MutableMap<String, InlyConnection> = ConcurrentHashMap()

    init {
        // Маршрут звука во время звонка — через соединение Telecom (C-0012: на Samsung иначе «Динамик» не включался).
        TelecomAudioRoute.request = { kind ->
            connections.values.singleOrNull { !it.key.startsWith(GROUP_PREFIX) }?.route(kind) ?: false
        }
    }

    /** Только своё активное соединение. null разрешает штатный AudioSwitch, false запрещает обход Telecom. */
    fun routeGroup(key: String, kind: AudioEndpointKind): Boolean? {
        // Нет ни своего, ни чужого системного звонка. У комнаты может работать AudioSwitch.
        val connection = connections[key] ?: return if (connections.isEmpty()) null else false
        return pending[key] == PendingState.Active && connection.state == Connection.STATE_ACTIVE &&
            connection.route(kind)
    }

    /** Состояние, о котором движок сообщил, пока соединения ещё не было. */
    val pending: MutableMap<String, PendingState> = ConcurrentHashMap()

    /** Состояние звонка, о котором движок сообщил системе. */
    sealed interface PendingState {
        /** Входящий принят Telecom, соединение может ещё создаваться. */
        data object Ringing : PendingState

        /** Разговор идёт. */
        data object Active : PendingState

        /** Звонок на удержании. */
        data object OnHold : PendingState

        /**
         * Звонок закончен.
         *
         * @property cause причина для системы (`DisconnectCause.*`).
         */
        data class Ended(val cause: Int) : PendingState
    }
}
