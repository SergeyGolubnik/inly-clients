/*
 * AttachmentDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: описывает создание загрузки вложения (`POST /v1/messages/attachments`) и ответ на часть
 * (`PUT …/:id/parts/:n`).
 * Зачем: имена полей — байт в байт как в контракте (GlassesVoice `backend/API.md`, «Вложения»): файл грузится
 * частями ≤ `part_bytes` (768 КБ), потому что nginx пускает тело ≤ 1 МБ (ADR-0037 iOS).
 * Связи: разбирает и собирает HttpAttachmentsBackend; в доменный AttachmentSlot превращает `toSlot()`.
 */

package chat.inly.messenger.services.backend.dto

import chat.inly.messenger.services.messages.AttachmentSlot
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Тело создания загрузки.
 *
 * @property contactId контакт, которому файл; в группе — `null`.
 * @property groupId группа (C-0051), ключ чата `g:<id>`; вложение группы — только шифрованное.
 * @property kind вид: `image | video | file | voice`.
 * @property mime тип содержимого.
 * @property size размер файла, байт.
 * @property name имя документа.
 * @property durationMs длительность голосового или видео, мс.
 * @property width ширина кадра.
 * @property height высота кадра.
 */
@Serializable
internal data class AttachmentCreateDto(
    @SerialName("contact_id") val contactId: String? = null,
    val kind: String,
    val mime: String,
    val size: Long,
    val name: String? = null,
    @SerialName("duration_ms") val durationMs: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val encrypted: Boolean? = null,
    @SerialName("group_id") val groupId: String? = null,
)

/**
 * Ответ на создание загрузки.
 *
 * @property id id вложения.
 * @property partBytes наибольший размер части, байт.
 */
@Serializable
internal data class AttachmentSlotDto(val id: String, @SerialName("part_bytes") val partBytes: Int) {
    /** Место на сервере модели приложения. */
    fun toSlot(): AttachmentSlot = AttachmentSlot(id = id.lowercase(), partBytes = partBytes)
}

/**
 * Ответ на часть.
 *
 * @property received сколько байт получено.
 * @property complete файл загружен целиком и проверен.
 */
@Serializable
internal data class PartResponseDto(val received: Long = 0, val complete: Boolean = false)
