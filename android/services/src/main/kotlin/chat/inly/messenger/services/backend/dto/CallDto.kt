/*
 * CallDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: описывает звонки — `POST /v1/calls` (запрос и билет), `POST /v1/calls/:id/answer`, `POST
 * /v1/calls/test-ring`, `POST /v1/calls/:id/block`.
 * Зачем: имена полей — байт в байт как в контракте (GlassesVoice `backend/API.md`, «Звонки»); форму проверяют тесты
 * по фикстурам `calls.request.link`, `calls.request.contact`, `calls.response.link`.
 * Связи: отправляет и разбирает HttpCallBackend; отвечает StubCallRoutes (отладка).
 */

package chat.inly.messenger.services.backend.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Куда звоним: ровно одно из полей.
 *
 * @property contactId строка контакта.
 * @property link звонок по ссылке.
 * @property code код прежней ссылки, чтобы перезвонить по ней.
 * @property test «Сова (проверка связи)».
 */
@Serializable
internal data class CallToBody(
    @SerialName("contact_id") val contactId: String? = null,
    val link: Boolean? = null,
    val code: String? = null,
)

/**
 * Тело `POST /v1/calls`.
 *
 * @property clientId ключ идемпотентности: повтор — тот же звонок.
 * @property to адресат.
 * @property label имя звонящего для страницы собеседника.
 * @property previewName показывать имя в превью ссылки (только для ссылки).
 * @property kind `audio` или `video`.
 */
@Serializable
internal data class CallCreateBody(
    @SerialName("client_id") val clientId: String,
    val to: CallToBody,
    val label: String? = null,
    @SerialName("preview_name") val previewName: Boolean? = null,
    val kind: String = KIND_AUDIO,
) {
    /** Постоянные значения тела. */
    companion object {
        /** Аудиозвонок. */
        const val KIND_AUDIO = "audio"

        /** Видеозвонок (этап G). */
        const val KIND_VIDEO = "video"
    }
}

/**
 * Билет звонка: ответ `POST /v1/calls`.
 *
 * @property callId звонок на сервере.
 * @property state состояние на момент ответа.
 * @property wsUrl адрес реле.
 * @property free звонок бесплатный.
 * @property maxSeconds предел длительности.
 * @property code код ссылки (только по ссылке).
 * @property url ссылка-звонок (только по ссылке).
 */
@Serializable
internal data class CallCreateResponse(
    @SerialName("call_id") val callId: String,
    val state: String = "created",
    @SerialName("ws_url") val wsUrl: String,
    val free: Boolean = false,
    @SerialName("max_seconds") val maxSeconds: Int = 0,
    val code: String? = null,
    val url: String? = null,
)

/**
 * Ответ `POST /v1/calls/:id/answer`.
 *
 * @property wsUrl адрес реле.
 */
@Serializable
internal data class CallAnswerResponse(@SerialName("ws_url") val wsUrl: String)
