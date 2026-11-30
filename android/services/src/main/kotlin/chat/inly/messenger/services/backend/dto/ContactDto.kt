/*
 * ContactDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: описывает контакт и ответы маршрутов контактов — `GET /v1/contacts`, `PATCH /v1/contacts/:id`,
 * `POST|DELETE /v1/contacts/:id/block`, `DELETE /v1/contacts/:id`.
 * Зачем: имена полей — байт в байт как в контракте (GlassesVoice `backend/API.md`, «Контакты и блоки»); форму
 * проверяют тесты по фикстуре `invites.redeem.response`.
 * Связи: разбирает HttpCommunicationBackend; отвечает StubCommunicationBackend; в модель Contact превращает
 * `toContact()`.
 */

package chat.inly.messenger.services.backend.dto

import chat.inly.messenger.models.communication.Contact
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Контакт в ответе сервера.
 *
 * @property id идентификатор пары устройств.
 * @property peerLastSeenAt «был в сети», секунды Unix.
 * @property lastCallAt последний звонок, секунды Unix.
 * @property muted «Без звука».
 * @property avatarVersion версия фото собеседника.
 * @property blocked блок в любую сторону.
 * @property deleted собеседник удалил данные.
 * @property createdAt когда контакт появился, секунды Unix.
 */
@Serializable
internal data class ContactDto(
    val id: String,
    @SerialName("peer_last_seen_at") val peerLastSeenAt: Long? = null,
    @SerialName("last_call_at") val lastCallAt: Long? = null,
    val muted: Boolean = false,
    @SerialName("avatar_version") val avatarVersion: Int? = null,
    val blocked: Boolean = false,
    val deleted: Boolean = false,
    @SerialName("created_at") val createdAt: Long? = null,
) {
    /** Контакт модели приложения. */
    fun toContact(): Contact = Contact(
        id = id,
        peerLastSeenAt = peerLastSeenAt,
        lastCallAt = lastCallAt,
        muted = muted,
        avatarVersion = avatarVersion,
        blocked = blocked,
        deleted = deleted,
        createdAt = createdAt,
    )
}

/**
 * Ответ `GET /v1/contacts`.
 *
 * @property contacts контакты устройства.
 */
@Serializable
internal data class ContactsResponse(val contacts: List<ContactDto> = emptyList())

/**
 * Тело `PATCH /v1/contacts/:id`: меняются только присланные поля.
 *
 * @property muted «Без звука»; `null` — не менять.
 */
@Serializable
internal data class ContactPatchRequest(
    val muted: Boolean? = null,
)

/**
 * Ответ `POST|DELETE /v1/contacts/:id/block`.
 *
 * @property blocked контакт теперь заблокирован.
 */
@Serializable
internal data class ContactBlockResponse(val blocked: Boolean = false)
