/*
 * CalendarDto.kt
 * Inly Android · Services · E2E
 *
 * Что делает: единый формат изменения календаря для конверта, очереди и переноса истории.
 * Зачем: повтор и новое устройство должны получить те же id, op и rev (ADR-103).
 * Связи: CalendarChange, зашифрованные сообщения, локальный архив и пакет истории.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.models.calendar.BirthDate
import chat.inly.messenger.models.calendar.CalendarChange
import kotlinx.serialization.Serializable

/**
 * Изменение из groups.md.
 *
 * @property id идентификатор события.
 * @property op идентификатор действия.
 * @property rev логическая версия события.
 * @property title новое название.
 * @property at момент начала, секунды Unix.
 * @property bday дата рождения.
 * @property removed признак удаления.
 */
@Serializable
public data class CalendarDto(
    val id: String,
    val op: String,
    val rev: Int,
    val title: String? = null,
    val at: Long? = null,
    val bday: BirthDateDto? = null,
    val removed: Boolean? = null,
) {
    /** Только проверенная операция попадает в историю. */
    public fun model(): CalendarChange? =
        CalendarChange(id, op, rev, title?.trim(), at, bday?.let { BirthDate(it.m, it.d, it.y) }, removed)
            .takeIf { it.valid }

    /** Преобразование из модели. */
    public companion object {
        /** Поля не пересоздаются при повторе. */
        public fun of(change: CalendarChange): CalendarDto = CalendarDto(
            change.id,
            change.op,
            change.rev,
            change.title,
            change.at,
            change.birthday?.let { BirthDateDto(it.month, it.day, it.year) },
            change.removed,
        )
    }
}

/**
 * Календарная дата без пояса.
 *
 * @property m месяц.
 * @property d день.
 * @property y год, если указан.
 */
@Serializable
public data class BirthDateDto(val m: Int, val d: Int, val y: Int? = null)
