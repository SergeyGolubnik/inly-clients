/*
 * LinkDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: описывает состояние ссылки — `GET /v1/links/:code` (с токеном устройства).
 * Зачем: имена полей — байт в байт как в контракте; форму проверяют тесты по фикстурам `links.contact.response` и
 * `links.call.response`.
 * Связи: разбирает HttpCommunicationBackend; отвечает StubCommunicationBackend.
 */

package chat.inly.messenger.services.backend.dto

import chat.inly.messenger.models.communication.LinkInfo
import chat.inly.messenger.models.communication.LinkKind
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Ссылка в ответе сервера.
 *
 * @property kind `contact` или `call`.
 * @property state состояние: `open`, `redeemed`, `ringing`, `ended`…
 * @property fromLabel имя пригласившего.
 * @property displayCode код для глаз.
 * @property callId звонок для ответа по ссылке.
 * @property contactId контакт после погашения (видит владелец приглашения).
 */
@Serializable
internal data class LinkDto(
    val kind: String,
    val state: String,
    @SerialName("from_label") val fromLabel: String? = null,
    @SerialName("display_code") val displayCode: String? = null,
    @SerialName("call_id") val callId: String? = null,
    @SerialName("contact_id") val contactId: String? = null,
    val reusable: Boolean = false,
) {
    /** Ссылка модели приложения для кода [code]; вид новее приложения — `null`. */
    fun toInfo(code: String): LinkInfo? = LinkKind.fromWire(kind)?.let { known ->
        LinkInfo(
            code = code,
            kind = known,
            state = state,
            fromLabel = fromLabel,
            callId = callId,
            contactId = contactId,
            displayCode = displayCode,
            reusable = reusable,
        )
    }
}
