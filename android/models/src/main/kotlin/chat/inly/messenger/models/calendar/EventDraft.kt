/*
 * EventDraft.kt
 * Inly Android · Models · Календарь
 *
 * Что делает: хранит незаконченную форму события и собирает из неё изменение.
 * Зачем: Android и десктоп одинаково переводят местное время в момент и не трогают неизменённые поля.
 * Связи: CalendarEvent, CalendarChange, ChatCalendarSheet, CalendarPane.
 */

package chat.inly.messenger.models.calendar

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Форма события.
 *
 * @property source событие, открытое для правки; `null` — новое.
 * @property isBirthday день рождения, а не обычное событие.
 * @property title название или имя.
 * @property start местное время начала обычного события.
 * @property birthday дата рождения; `null` — ещё не выбрана.
 * @property zone пояс, в котором открыта форма.
 */
public data class EventDraft(
    val source: CalendarEvent?,
    val isBirthday: Boolean,
    val title: String,
    val start: LocalDateTime,
    val birthday: BirthDate?,
    val zone: ZoneId,
) {
    /** Момент начала. Нетронутое время не пересчитываем: осенью один и тот же час бывает дважды. */
    private val at: Long
        get() = source?.at?.takeIf { local(it, zone) == start } ?: start.atZone(zone).toEpochSecond()

    /**
     * Готовый итог; `null` — форма не заполнена. [current] — то же событие сейчас: его версия могла вырасти, пока
     * форма была открыта.
     */
    public fun save(current: CalendarEvent? = null): SavedEvent? {
        // Поля другого вида события в изменение не попадают.
        val name = title.trim()
        val moment = at.takeIf { !isBirthday }
        val date = birthday.takeIf { isBirthday }
        val known = source?.copy(rev = maxOf(source.rev, current?.rev ?: 0))
        val change = when {
            known != null -> known.edit(name, moment, date)
            date != null -> CalendarChange.birthday(name, date)
            moment != null -> CalendarChange.event(name, moment)
            else -> null
        }
        val id = known?.id ?: change?.id ?: return null
        val rev = change?.rev ?: known?.rev ?: 1
        val complete = isBirthday == (date != null) && change?.valid != false
        return SavedEvent(CalendarEvent(id, name, moment, date, rev), change).takeIf { complete }
    }

    /** Открытие формы. */
    public companion object {
        /** Новое событие на ближайший целый час либо пустой день рождения. */
        public fun new(isBirthday: Boolean, now: Long, zone: ZoneId): EventDraft =
            EventDraft(null, isBirthday, "", local(now, zone).truncatedTo(ChronoUnit.HOURS).plusHours(1), null, zone)

        /** Правка события [event]. */
        public fun of(event: CalendarEvent, now: Long, zone: ZoneId): EventDraft =
            EventDraft(event, event.birthday != null, event.title, local(event.at ?: now, zone), event.birthday, zone)

        /** Местное время момента [seconds]. */
        private fun local(seconds: Long, zone: ZoneId): LocalDateTime =
            Instant.ofEpochSecond(seconds).atZone(zone).toLocalDateTime()
    }
}
