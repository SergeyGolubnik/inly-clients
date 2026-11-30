/*
 * InviteDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: описывает приглашения — `GET /v1/invites` (список действующих), `POST /v1/invites`,
 * `POST /v1/invites/:code/redeem`, `DELETE /v1/invites/:code`.
 * Зачем: имена полей — байт в байт как в контракте (GlassesVoice `backend/API.md`, «Приглашения и ссылки»); форму
 * проверяют тесты по фикстурам `invites.request`, `invites.response`, `invites.redeem.response`.
 * Связи: отправляет и разбирает HttpCommunicationBackend; отвечает StubCommunicationBackend.
 */

package chat.inly.messenger.services.backend.dto

import chat.inly.messenger.models.communication.ActiveInvite
import chat.inly.messenger.models.communication.InviteTicket
import chat.inly.messenger.models.communication.RedeemResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Запрос приглашения.
 *
 * @property kind вид приглашения — всегда `contact` (ссылку-звонок создаёт `POST /v1/calls`).
 * @property language свой язык.
 * @property label имя пригласившего; `null` — не называться.
 * @property reusable личная ссылка-визитка (ADR-041): «Мой QR» — одна постоянная ссылка, сервер отдаёт её же.
 */
@Serializable
internal data class InviteRequest(
    val kind: String = KIND_CONTACT,
    val language: String,
    val label: String? = null,
    val reusable: Boolean = true,
) {
    /** Постоянные значения запроса. */
    companion object {
        /** Приглашение в контакты. */
        const val KIND_CONTACT = "contact"
    }
}

/**
 * Ответ на приглашение.
 *
 * @property code код в каноническом виде.
 * @property displayCode код для глаз «XXXX-XXXX».
 * @property url ссылка `https://inly.chat/c/<код>`.
 * @property expiresAt срок действия, секунды Unix.
 * @property reusable личная многоразовая ссылка.
 */
@Serializable
internal data class InviteResponse(
    val code: String,
    @SerialName("display_code") val displayCode: String? = null,
    val url: String,
    @SerialName("expires_at") val expiresAt: Long? = null,
    val reusable: Boolean = false,
) {
    /** Приглашение модели приложения. */
    fun toTicket(): InviteTicket =
        InviteTicket(
            code = code,
            displayCode = displayCode ?: code,
            url = url,
            expiresAt = expiresAt,
            reusable = reusable,
        )
}

/**
 * Действующее приглашение в ответе `GET /v1/invites`.
 *
 * @property code код в каноническом виде.
 * @property displayCode код для глаз «XXXX-XXXX».
 * @property url ссылка `https://inly.chat/c/<код>`.
 * @property createdAt когда код выдан, секунды Unix.
 * @property expiresAt когда код перестанет действовать, секунды Unix.
 * @property label имя, под которым приглашали; `null` — без имени.
 * @property reusable личная многоразовая ссылка без срока.
 */
@Serializable
internal data class ActiveInviteDto(
    val code: String,
    @SerialName("display_code") val displayCode: String? = null,
    val url: String,
    @SerialName("created_at") val createdAt: Long = 0L,
    @SerialName("expires_at") val expiresAt: Long = 0L,
    val label: String? = null,
    val reusable: Boolean = false,
) {
    /** Приглашение модели приложения; пустое имя — «без имени». */
    fun toInvite(): ActiveInvite = ActiveInvite(
        code = code,
        displayCode = displayCode ?: code,
        url = url,
        createdAt = createdAt,
        expiresAt = expiresAt,
        label = label?.takeIf(String::isNotBlank),
        reusable = reusable,
    )
}

/**
 * Ответ `GET /v1/invites`: действующие приглашения, новые сверху.
 *
 * @property invites коды устройства.
 */
@Serializable
internal data class InviteListResponse(val invites: List<ActiveInviteDto> = emptyList())

/**
 * Ответ на погашение кода.
 *
 * @property contact контакт, появившийся у обоих.
 * @property fromLabel имя пригласившего — один раз, для «Как записать?».
 */
@Serializable
internal data class RedeemResponse(
    val contact: ContactDto,
    @SerialName("from_label") val fromLabel: String? = null,
) {
    /** Итог модели приложения. */
    fun toResult(): RedeemResult = RedeemResult(contact = contact.toContact(), fromLabel = fromLabel)
}

/**
 * Ответ `DELETE /v1/invites/:code`.
 *
 * @property revoked приглашение отозвано.
 */
@Serializable
internal data class RevokeResponse(val revoked: Boolean = false)
