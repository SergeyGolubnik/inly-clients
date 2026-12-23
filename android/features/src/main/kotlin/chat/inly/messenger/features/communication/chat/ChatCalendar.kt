/*
 * ChatCalendar.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: открывает календарь группы, отправляет изменения и хранит напоминания этого устройства.
 * Зачем: повтор сохраняет идентификаторы операций, а новый участник получает прежние события дословно (ADR-103).
 * Связи: ChatViewModel, ChatStateBuilder, MessagesService, ReminderPreferences, ChatCalendarSheet.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.models.calendar.CalendarChange
import chat.inly.messenger.models.calendar.CalendarEvent
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.calendar.GroupCalendar
import chat.inly.messenger.models.calendar.ReminderPlan
import chat.inly.messenger.models.calendar.SavedEvent
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.missingEvents
import kotlinx.coroutines.launch

/**
 * Действия календаря текущего чата.
 *
 * @property ctx состояние и зависимости этого чата.
 */
internal class ChatCalendar(private val ctx: ChatContext) {
    /** Моя обычная группа. Проверяем ещё раз в момент действия. */
    private fun entry(): GroupEntry? = ctx.deps.groups?.groups?.value.orEmpty()
        .firstOrNull { ctx.env.messagesEnabled() && it.group.chatKey == ctx.contactId && !it.group.isChannel }

    /** История этой группы. */
    private fun messages(): List<ChatMessage> = ctx.deps.messages.state.value.messages(ctx.contactId)

    /** Открыть календарь, если группа ещё доступна. */
    fun open() {
        if (entry() != null) ctx.update { it.copy(calendarOpen = true) }
    }

    /** Вернуться к переписке. */
    fun dismiss() {
        ctx.update { it.copy(calendarOpen = false) }
    }

    /** Сначала выбор напоминания, потом событие: расчёт не должен показать уже прошедший момент. */
    fun save(saved: SavedEvent, reminder: CalendarReminder?) {
        if (entry() == null) return
        // Момент, который прошёл при выборе, уведомлением не показываем.
        val passed = reminder?.let {
            ReminderPlan.passed(ctx.contactId, saved.event, it, ctx.env.wallClock.nowEpochSeconds(), ctx.env.zone())
        }
        ctx.deps.chatPrefs.setReminder(ctx.contactId, saved.event.id, reminder, passed.orEmpty())
        saved.change?.let { send(listOf(it)) }
    }

    /** Удалить событие у всех и напоминание здесь. */
    fun remove(event: CalendarEvent) {
        if (entry() == null) return
        ctx.deps.chatPrefs.setReminder(ctx.contactId, event.id, null)
        send(listOf(event.remove()))
    }

    /** Повторить предстоящие события для новых участников. */
    fun share() {
        entry()?.let { send(it.missingEvents(messages(), ctx.env.wallClock.nowEpochSeconds(), ctx.env.zone())) }
    }

    /** Повторяем только неотправленные операции из этой группы. */
    fun retry() {
        // Отправленные и уже повторяемые операции пропускаем.
        val calendar = GroupCalendar.from(messages())
        ctx.scope.launch {
            for (id in calendar.failedIds) {
                if (entry() == null) break
                ctx.deps.messages.retry(id, ctx.contactId)
            }
        }
    }

    /** Изменения сразу попадают в историю и в очередь отправки, даже без сети. */
    private fun send(changes: List<CalendarChange>) {
        ctx.scope.launch {
            for (change in changes) {
                if (entry() == null) break
                ctx.deps.messages.changeCalendar(ctx.contactId, change)
            }
        }
    }
}
