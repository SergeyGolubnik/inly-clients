/*
 * CalendarReminder.kt
 * Inly Android · Models · Календарь
 *
 * Что делает: перечисляет варианты местного напоминания.
 * Зачем: выбор хранится на устройстве строкой, поэтому значения нельзя переименовывать.
 * Связи: ReminderPlan, ChatPreferences, форма события.
 */

package chat.inly.messenger.models.calendar

/**
 * Когда напомнить. Отсутствие выбора — не напоминать.
 *
 * @property wire запись в настройках устройства.
 */
public enum class CalendarReminder(public val wire: String) {
    /** В момент начала, для дня рождения — в этот день в 9:00. */
    START("start"),

    /** За час, только для обычного события. */
    HOUR("hour"),

    /** Накануне: в то же местное время, для дня рождения — в 9:00. */
    DAY("day"),
    ;

    /** Разбор и ключ настройки. */
    public companion object {
        /** Неизвестная запись — не напоминать. */
        public fun of(wire: String?): CalendarReminder? = entries.firstOrNull { it.wire == wire }

        /** Ключ выбора для события [eventId] чата [chatKey]. */
        public fun key(chatKey: String, eventId: String): String = "$chatKey|$eventId"

        /** Начало ключей всех событий чата. */
        public fun prefix(chatKey: String): String = "$chatKey|"
    }
}
