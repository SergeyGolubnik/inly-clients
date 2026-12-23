/*
 * ReminderPreferences.kt
 * Inly Android · Services · Календарь
 *
 * Что делает: описывает личные напоминания о событиях групп.
 * Зачем: напоминания не видны группе и не переносятся на другие устройства (ADR-103).
 * Связи: ChatPreferences, StoredReminderPreferences, ReminderPlanner.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.calendar.CalendarReminder

/** Локальный выбор напоминаний для Android и десктопа. */
public interface ReminderPreferences {
    /**
     * Запоминает выбор для события [eventId] чата [chatKey]; `null` — не напоминать. Отметки [passed] ставятся той
     * же записью: уже прошедший момент не показываем.
     */
    public fun setReminder(
        chatKey: String,
        eventId: String,
        reminder: CalendarReminder?,
        passed: Set<String> = emptySet(),
    ): Unit = Unit

    /** Запоминает показанные напоминания [marks]. */
    public fun markReminded(marks: Set<String>): Unit = Unit

    /** Убирает напоминания чата [chatKey]. */
    public fun forgetReminders(chatKey: String): Unit = Unit
}
