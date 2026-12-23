/*
 * AlbumDto.kt
 * Inly Android · Services · E2E
 *
 * Что делает: единый формат изменения альбома для конверта, очереди и переноса истории.
 * Зачем: повтор и новое устройство должны получить те же id, op и rev (ADR-107).
 * Связи: AlbumChange, зашифрованные сообщения, локальный архив и пакет истории.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.models.albums.AlbumChange
import kotlinx.serialization.Serializable

/**
 * Изменение из groups.md.
 *
 * @property id идентификатор альбома.
 * @property op идентификатор действия.
 * @property rev логическая версия альбома.
 * @property name новое название.
 * @property add добавленные id сообщений.
 * @property drop убранные id сообщений.
 * @property copy id сообщения, чьё фото приложено.
 * @property at время исходного сообщения копии.
 * @property removed признак удаления.
 */
@Serializable
public data class AlbumDto(
    val id: String,
    val op: String,
    val rev: Int,
    val name: String? = null,
    val add: List<String>? = null,
    val drop: List<String>? = null,
    val copy: String? = null,
    val at: Long? = null,
    val removed: Boolean? = null,
) {
    /** Только проверенная операция попадает в историю. */
    public fun model(): AlbumChange? =
        AlbumChange(id, op, rev, name?.trim(), add, drop, copy, at, removed).takeIf { it.valid }

    /** Операция верна, а файл приложен ровно тогда, когда это копия. */
    internal fun complete(hasFile: Boolean): Boolean = model() != null && (copy != null) == hasFile

    /** Преобразование из модели. */
    public companion object {
        /** Поля не пересоздаются при повторе. */
        public fun of(change: AlbumChange): AlbumDto = AlbumDto(
            change.id,
            change.op,
            change.rev,
            change.name,
            change.add,
            change.drop,
            change.copy,
            change.at,
            change.removed,
        )
    }
}
