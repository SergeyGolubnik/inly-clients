/*
 * CallState.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: описывает звонок на этом телефоне для экрана, уведомления и системы: фаза, роль, собеседник, ссылка,
 * предупреждение, отказ, время ответа и конца, маршрут звука.
 * Зачем: экран не копирует состояние движка, а вычисляет поверх него (ADR-0009 iOS); длительность в конце считается
 * по сохранённой отметке конца, а не по «сейчас» — иначе «0:30» через полторы минуты становится «2:00» (ERR-0217
 * iOS).
 * Связи: отдаёт CallService.state; читают CallViewModel, CallActivity, уведомление. Время — монотонные часы движка
 * (мс), поэтому экран считает таймер по Clock.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.models.call.CallIncoming
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.models.call.CallRole
import chat.inly.messenger.services.call.video.CallVideoState

/**
 * Состояние звонка.
 *
 * @property phase фаза: нет звонка, создаётся, входящий звонит, вызываем, разговор, переподключение, конец.
 * @property role роль этого телефона; `null` — звонка нет.
 * @property serial номер звонка на этом телефоне: растёт с каждым новым, чтобы экран отличал «свёрнут этот звонок».
 * @property callId звонок на сервере; `null` — ещё не создан или ответ на входящий в пути.
 * @property request заявка исходящего (для «Перезвонить» и подписей); `null` у входящего.
 * @property incoming входящий звонок (пока звонит и после ответа); `null` — звонок не входящий.
 * @property peerContactId строка контакта собеседника; `null` — ссылка, «Сова» или неизвестно.
 * @property isTest звонок «Сове (проверка связи)» (исходящий или её обратный).
 * @property linkUrl ссылка-звонок (QR и «Поделиться»); `null` — не звонок по ссылке.
 * @property linkCode код ссылки: по нему можно перезвонить по той же ссылке.
 * @property linkCallerName имя звонящего из ссылки при ответе по ссылке.
 * @property peerConnected собеседник на связи (подключён к реле).
 * @property peerOnHold собеседник на удержании.
 * @property isMuted мой микрофон выключен.
 * @property isOnHold я на удержании (входящий сотовый, потеря фокуса звука).
 * @property warning последнее предупреждение сервера.
 * @property failure последний отказ (до или во время звонка).
 * @property answeredAtMillis когда ответили, монотонные часы приложения, мс.
 * @property endedAtMillis когда звонок закончился, монотонные часы, мс.
 * @property route куда играет звук сейчас; `null` — звук не идёт.
 * @property hasHeadset подключена гарнитура с микрофоном (пункт «Гарнитура» в меню «Звук»).
 * @property video видео звонка: камеры, кадры собеседника, транспорт (этап G).
 */
public data class CallState(
    val phase: CallPhase = CallPhase.Idle,
    val role: CallRole? = null,
    val serial: Int = 0,
    val callId: String? = null,
    val request: CallRequest? = null,
    val incoming: CallIncoming? = null,
    val peerContactId: String? = null,
    val isTest: Boolean = false,
    val linkUrl: String? = null,
    val linkCode: String? = null,
    val linkCallerName: String? = null,
    val peerConnected: Boolean = false,
    val peerOnHold: Boolean = false,
    val isMuted: Boolean = false,
    val isOnHold: Boolean = false,
    val warning: CallWarning? = null,
    val failure: CallFailure? = null,
    val answeredAtMillis: Long? = null,
    val endedAtMillis: Long? = null,
    val route: CallRoute? = null,
    val hasHeadset: Boolean = false,
    val video: CallVideoState = CallVideoState(),
) {
    /** Звонок идёт или готовится. */
    public val isLive: Boolean
        get() = phase.isLive

    /** Секунд разговора на момент [nowMillis]; `null` — на звонок не ответили. */
    public fun elapsedSeconds(nowMillis: Long): Int? {
        // Когда ответили: без ответа времени нет.
        val answered = answeredAtMillis ?: return null
        return (maxOf(0L, nowMillis - answered) / MILLIS_IN_SECOND).toInt()
    }

    /** Длительность разговора по сохранённой отметке конца (ERR-0217): не меняется после конца звонка. */
    public val durationSeconds: Int?
        get() {
            // Когда ответили и когда закончилось: без ответа длительности нет.
            val answered = answeredAtMillis ?: return null
            val ended = endedAtMillis ?: return null
            return (maxOf(0L, ended - answered) / MILLIS_IN_SECOND).toInt()
        }

    /** Значения состояния. */
    private companion object {
        /** Миллисекунд в секунде. */
        const val MILLIS_IN_SECOND = 1000L
    }
}
