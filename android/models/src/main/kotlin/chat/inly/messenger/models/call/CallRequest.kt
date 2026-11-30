/*
 * CallRequest.kt
 * Inly Android · Models · Звонки
 *
 * Что делает: заявка на исходящий звонок — кому, имя для страницы собеседника, видео; `clientId` делает повтор
 * запроса тем же звонком.
 * Зачем: тело `POST /v1/calls` (GlassesVoice `backend/API.md` «Звонки»); при потерянном ответе сети повтор с тем же
 * `client_id` не оставляет «сироту», который занимает устройство (ERR-0218 iOS).
 * Связи: строит экран/ViewModel, принимает CallService, отправляет HttpCallBackend. Аналог на iOS —
 * CallRequest.swift.
 */

package chat.inly.messenger.models.call

/**
 * Заявка на исходящий звонок.
 *
 * @property target кому звоним.
 * @property clientId ключ идемпотентности (UUID): повтор запроса — тот же звонок.
 * @property label имя звонящего для страницы собеседника; `null` — не называться.
 * @property previewName показывать имя звонящего в превью ссылки в мессенджере.
 * @property video видеозвонок: камера включена с начала (этап G).
 */
public data class CallRequest(
    val target: CallTarget,
    val clientId: String,
    val label: String? = null,
    val previewName: Boolean = true,
    val video: Boolean = false,
)
