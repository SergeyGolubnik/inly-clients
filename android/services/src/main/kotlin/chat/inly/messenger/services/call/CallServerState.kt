/*
 * CallServerState.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: состояние звонка из сообщений реле `hello` и `state` и ответа `GET /v1/calls/:id`: состояние сервера,
 * причина конца, время ответа, предел и цена.
 * Зачем: движок отражает переходы сервера (`created → ringing → active → ended | failed`), не разбирая JSON.
 * Связи: создаёт CallSignalParser и HttpCallBackend; читает LiveCallEngine. Аналог на iOS — CallServerState.swift.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallEndReason

/**
 * Состояние звонка на сервере.
 *
 * @property state `created`, `ringing`, `active`, `ended` или `failed`; пусто — сервер не прислал.
 * @property reason причина конца (для `ended` и `failed`).
 * @property answeredAt когда ответили, секунды Unix; `null` — ещё нет.
 * @property maxSeconds предел длительности, секунд; 0 — не прислан.
 * @property chargedCents сколько токенов стоил звонок (приходит в конце).
 * @property contactId строка контакта собеседника у спрашивающего; `null` — ссылка, «Сова» или неизвестно.
 * @property isVideo звонок с камерой с начала.
 * @property videoTransport транспорт видео из `hello.video` после переподключения: `webrtc` или `relay`.
 * @property videoPeerOn камера собеседника включена (`hello.video.peer_on`).
 */
internal data class CallServerState(
    val state: String,
    val reason: String? = null,
    val answeredAt: Long? = null,
    val maxSeconds: Int = 0,
    val chargedCents: Int = 0,
    val contactId: String? = null,
    val isVideo: Boolean = false,
    val videoTransport: String? = null,
    val videoPeerOn: Boolean = false,
) {
    /** Звонок закончен: `ended` или `failed`. */
    val isOver: Boolean
        get() = state == STATE_ENDED || state == STATE_FAILED

    /** Звонок звонит или создан: входящий ещё можно принять. */
    val isRinging: Boolean
        get() = state == STATE_RINGING || state == STATE_CREATED

    /** Причина конца как значение модели. */
    val endReason: CallEndReason
        get() = CallEndReason.fromServer(reason)

    /** Значения `state` сервера. */
    companion object {
        /** Звонок создан. */
        const val STATE_CREATED = "created"

        /** Звонок звонит. */
        const val STATE_RINGING = "ringing"

        /** Идёт разговор. */
        const val STATE_ACTIVE = "active"

        /** Звонок закончен. */
        const val STATE_ENDED = "ended"

        /** Звонок не состоялся. */
        const val STATE_FAILED = "failed"
    }
}
