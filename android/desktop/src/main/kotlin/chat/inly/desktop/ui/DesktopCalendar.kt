/*
 * DesktopCalendar.kt
 * Inly Android · Десктоп · Чат
 *
 * Что делает: собирает календарь открытой группы и выполняет его действия.
 * Зачем: группа могла закрыться или смениться, пока панель на экране, поэтому ключ проверяется в момент действия.
 * Связи: CalendarPane, DesktopAppState, GroupCalendar, ReminderPlan, ChatPreferences (C-0115).
 */
package chat.inly.desktop.ui

import chat.inly.messenger.models.calendar.CalendarChange
import chat.inly.messenger.models.calendar.CalendarEvent
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.calendar.ReminderPlan
import chat.inly.messenger.models.calendar.SavedEvent
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.missingEvents
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Действия календаря. Ключ группы передаёт панель.
 *
 * @property chat сервисы чатов.
 * @property scope область приложения.
 * @property open группа открытого чата сейчас; `null` — личный чат или доступа больше нет.
 */
class DesktopCalendar(
    private val chat: ChatServices,
    private val scope: CoroutineScope,
    private val open: () -> GroupEntry?,
) {
    /** Открытая обычная группа с ключом [key]. */
    private fun entry(key: String): GroupEntry? = open()?.takeIf { it.group.chatKey == key && !it.group.isChannel }

    /** Сначала выбор напоминания, потом событие: уже прошедший момент не показываем. */
    fun save(key: String, saved: SavedEvent, reminder: CalendarReminder?) {
        if (entry(key) == null) return
        // Уже прошедшие моменты этого события.
        val passed = reminder?.let { ReminderPlan.passed(key, saved.event, it, now(), ZoneId.systemDefault()) }
        chat.preferences.setReminder(key, saved.event.id, reminder, passed.orEmpty())
        saved.change?.let { send(key, listOf(it)) }
    }

    /** Удалить событие у всех и напоминание здесь. */
    fun remove(key: String, event: CalendarEvent) {
        if (entry(key) == null) return
        chat.preferences.setReminder(key, event.id, null)
        send(key, listOf(event.remove()))
    }

    /** События, которых не видит новый участник. */
    fun missing(key: String, messages: List<ChatMessage>): List<CalendarChange> =
        entry(key)?.missingEvents(messages, now(), ZoneId.systemDefault()).orEmpty()

    /** Повторить предстоящие события для новых участников. */
    fun share(key: String) = send(key, missing(key, chat.messages.state.value.messages(key)))

    /** Повтор ожидающих операций с теми же client_id. */
    fun retry(key: String, ids: List<String>) {
        scope.launch {
            for (id in ids) if (entry(key) != null) chat.messages.retry(id, key)
        }
    }

    /** Изменения сразу попадают в историю и очередь отправки, даже без сети. */
    private fun send(key: String, changes: List<CalendarChange>) {
        scope.launch {
            for (change in changes) if (entry(key) != null) chat.messages.changeCalendar(key, change)
        }
    }

    /** Текущее время, секунды Unix. */
    private fun now(): Long = Instant.now().epochSecond
}
