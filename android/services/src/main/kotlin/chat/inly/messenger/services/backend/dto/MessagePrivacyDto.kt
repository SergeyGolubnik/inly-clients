/*
 * MessagePrivacyDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: описывает тело и ответ `GET|PATCH /v1/messages/settings`: «Прочитано» и «Был в сети».
 * Зачем: имена полей — байт в байт как в контракте (GlassesVoice `backend/API.md`, «Сообщения»); `null` в теле запроса
 * не уходит — поле не меняется.
 * Связи: разбирает и собирает HttpMessagePrivacy; в доменный тип превращает `toPrivacy()`.
 */

package chat.inly.messenger.services.backend.dto

import chat.inly.messenger.services.messages.MessagePrivacy
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Тело `PATCH`: только меняемые поля.
 *
 * @property readReceipts «Прочитано»; `null` — не менять.
 * @property lastSeen «Был в сети»; `null` — не менять.
 */
@Serializable
internal data class MessagePrivacyRequestDto(
    @SerialName("read_receipts") val readReceipts: Boolean? = null,
    @SerialName("last_seen") val lastSeen: Boolean? = null,
)

/**
 * Значения приватности.
 *
 * @property readReceipts «Прочитано».
 * @property lastSeen «Был в сети».
 */
@Serializable
internal data class MessagePrivacyValuesDto(
    @SerialName("read_receipts") val readReceipts: Boolean = true,
    @SerialName("last_seen") val lastSeen: Boolean = true,
)

/**
 * Ответ: `{ "settings": { … } }`.
 *
 * @property settings значения приватности.
 */
@Serializable
internal data class MessagePrivacyResponseDto(val settings: MessagePrivacyValuesDto = MessagePrivacyValuesDto()) {
    /** Значения модели. */
    fun toPrivacy(): MessagePrivacy = MessagePrivacy(settings.readReceipts, settings.lastSeen)
}
