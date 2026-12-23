/*
 * SavedEvent.kt
 * Inly Android · Models · Календарь
 *
 * Что делает: хранит итог формы: событие и изменение для группы.
 * Зачем: напоминание можно поменять без отправки чего-либо в группу.
 * Связи: EventDraft, ChatCalendar, AppState.
 */

package chat.inly.messenger.models.calendar

/**
 * Итог формы.
 *
 * @property event событие после сохранения, по нему ставится напоминание.
 * @property change изменение для группы; `null` — поменялось только напоминание.
 */
public data class SavedEvent(val event: CalendarEvent, val change: CalendarChange?)
