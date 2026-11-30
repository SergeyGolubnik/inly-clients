/*
 * BlocksDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: описывает «Заблокированные» — `GET /v1/blocks` и ответ `DELETE /v1/blocks/:id`.
 * Зачем: имена полей — байт в байт как в контракте; форму проверяют тесты по фикстуре `blocks.response`.
 * Связи: разбирает HttpCommunicationBackend; отвечает StubCommunicationBackend.
 */

package chat.inly.messenger.services.backend.dto

import chat.inly.messenger.models.communication.BlockKind
import chat.inly.messenger.models.communication.BlockRecord
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Запись блока в ответе сервера.
 *
 * @property id идентификатор блока.
 * @property kind вид: `contact` или `guest`.
 * @property contactId контакт, если блок контакта.
 * @property createdAt когда заблокировали, секунды Unix.
 * @property expiresAt до какого времени действует блок гостя, секунды Unix.
 */
@Serializable
internal data class BlockDto(
    val id: String,
    val kind: String,
    @SerialName("contact_id") val contactId: String? = null,
    @SerialName("created_at") val createdAt: Long? = null,
    @SerialName("expires_at") val expiresAt: Long? = null,
) {
    /** Запись модели приложения; запись неизвестного вида (новее приложения) отбрасывается. */
    fun toRecord(): BlockRecord? = BlockKind.fromWire(kind)?.let { known ->
        BlockRecord(id = id, kind = known, contactId = contactId, createdAt = createdAt, expiresAt = expiresAt)
    }
}

/**
 * Ответ `GET /v1/blocks`.
 *
 * @property blocks блоки устройства.
 */
@Serializable
internal data class BlocksResponse(val blocks: List<BlockDto> = emptyList())

/**
 * Ответ `DELETE /v1/blocks/:id`.
 *
 * @property unblocked блок снят.
 */
@Serializable
internal data class UnblockResponse(val unblocked: Boolean = false)
