/*
 * CalendarEvent.kt
 * Inly Android · Models · Календарь
 *
 * Что делает: хранит видимое состояние события и создаёт следующие действия.
 * Зачем: правка несёт только изменённые поля, поэтому чужая одновременная правка другого поля сохраняется.
 * Связи: GroupCalendar, CalendarChange, экраны календаря Android и десктопа.
 */

package chat.inly.messenger.models.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Событие с максимальной известной версией. Заполнено ровно одно из [at] и [birthday].
 *
 * @property id идентификатор события.
 * @property title название или имя именинника.
 * @property at момент начала, секунды Unix.
 * @property birthday дата рождения.
 * @property rev логическая версия события.
 */
public data class CalendarEvent(
    val id: String,
    val title: String,
    val at: Long?,
    val birthday: BirthDate?,
    val rev: Int,
) {
    /** Местный день события. У дня рождения — ближайший, начиная с [today]. */
    public fun day(zone: ZoneId, today: LocalDate): LocalDate =
        birthday?.next(today) ?: Instant.ofEpochSecond(at ?: 0).atZone(zone).toLocalDate()

    /** Правка до формы; `null` — ничего не изменилось. */
    public fun edit(title: String, at: Long?, birthday: BirthDate?): CalendarChange? {
        // Неизменённые поля не отправляем.
        val name = title.trim().takeIf { it != this.title }
        val moved = at != this.at || birthday != this.birthday
        if (name == null && !moved) return null
        return CalendarChange(
            id,
            CalendarChange.newId(),
            rev + 1,
            title = name,
            at = at.takeIf { moved },
            birthday = birthday.takeIf { moved },
        )
    }

    /** Окончательное удаление события. */
    public fun remove(): CalendarChange = CalendarChange(id, CalendarChange.newId(), rev + 1, removed = true)
}
