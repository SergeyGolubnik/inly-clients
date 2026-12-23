/*
 * CalendarChange.kt
 * Inly Android · Models · Календарь
 *
 * Что делает: описывает и проверяет изменение события группы.
 * Зачем: неверные даты, пустые названия и смешанные действия нельзя включать в календарь.
 * Связи: CalendarEvent, GroupCalendar, поле cal в ChatMessage.
 */

package chat.inly.messenger.models.calendar

import java.util.UUID

/**
 * Изменение названия и/или даты события либо удаление. Повторно отправляется с тем же [op].
 *
 * @property id идентификатор события.
 * @property op идентификатор действия.
 * @property rev логическая версия события.
 * @property title новое название.
 * @property at момент начала обычного события, секунды Unix.
 * @property birthday дата рождения вместо момента.
 * @property removed признак удаления.
 */
public data class CalendarChange(
    val id: String,
    val op: String,
    val rev: Int,
    val title: String? = null,
    val at: Long? = null,
    val birthday: BirthDate? = null,
    val removed: Boolean? = null,
) {
    /** Действие меняет дату. */
    public val hasDate: Boolean get() = at != null || birthday != null

    /** Канонические UUID, допустимая версия и ровно одно действие. */
    public val valid: Boolean
        get() = uuid.matches(id) && uuid.matches(op) && rev in 1..MAX_REV && fieldsValid && when (removed) {
            null -> if (rev == 1) title != null && hasDate else title != null || hasDate
            else -> removed && rev > 1 && title == null && !hasDate
        }

    /** Каждое указанное поле само по себе верно. */
    private val fieldsValid: Boolean
        get() = (title == null || isTitle(title)) && (at == null || birthday == null) &&
            (at == null || at in 1..MAX_AT) && birthday?.valid != false

    /** Пределы содержимого и создание события. */
    public companion object {
        /** Размер названия в единицах UTF-16. */
        public const val MAX_TITLE: Int = 120

        /** Последняя секунда 2099 года UTC. */
        public const val MAX_AT: Long = 4_102_444_799

        /** Верхняя граница логической версии. */
        private const val MAX_REV = 1_000_000_000

        /** Каноническая запись идентификаторов. */
        private val uuid = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")

        /** Обрезанное непустое название в пределах контракта. */
        private fun isTitle(title: String): Boolean =
            title.isNotBlank() && title.length <= MAX_TITLE && title == title.trim()

        /** Новое событие в момент [at]. */
        public fun event(title: String, at: Long): CalendarChange =
            CalendarChange(newId(), newId(), 1, title = title.trim(), at = at)

        /** Новый день рождения. */
        public fun birthday(title: String, date: BirthDate): CalendarChange =
            CalendarChange(newId(), newId(), 1, title = title.trim(), birthday = date)

        /** Случайный идентификатор в нижнем регистре. */
        internal fun newId(): String = UUID.randomUUID().toString()
    }
}
