/*
 * GroupCalendar.kt
 * Inly Android · Models · Календарь
 *
 * Что делает: сводит изменения календаря одной группы независимо от порядка их доставки.
 * Зачем: перенос времени и исправление названия, сделанные одновременно, должны сохраниться оба (ADR-103).
 * Связи: ChatMessage, CalendarChange, CalendarEvent, ReminderPlan.
 */

package chat.inly.messenger.models.calendar

import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import java.time.LocalDate
import java.time.ZoneId

/**
 * Календарь группы с состоянием очереди, включая ещё не отправленные удаления.
 *
 * @property events все известные события.
 * @property pending есть изменения без подтверждения.
 * @property failedIds строки для повтора отправки.
 */
public data class GroupCalendar(val events: List<CalendarEvent>, val pending: Boolean, val failedIds: List<String>) {
    /** Сегодня и позже, ближайшие первыми. В одном дне дни рождения выше. */
    public fun upcoming(zone: ZoneId, today: LocalDate): List<CalendarEvent> =
        events.filter { !it.day(zone, today).isBefore(today) }
            .sortedWith(compareBy({ it.day(zone, today) }, { it.at ?: 0L }, { it.title }, { it.id }))

    /** Прошедшие обычные события, недавние первыми. */
    public fun past(zone: ZoneId, today: LocalDate): List<CalendarEvent> =
        events.filter { it.day(zone, today).isBefore(today) }
            .sortedWith(compareByDescending<CalendarEvent> { it.at ?: 0L }.thenBy { it.title }.thenBy { it.id })

    /** Сборка из локальной истории одной группы. */
    public companion object {
        /** Равные версии различаем по идентификатору действия, без часов устройства. */
        private val order = compareBy<CalendarChange>({ it.rev }, { it.op })

        /** Порядок прихода и повторы на итог не влияют. */
        public fun from(messages: List<ChatMessage>): GroupCalendar {
            // В истории рядом обычные сообщения и покупки.
            val rows = messages.filter { !it.deleted && it.cal != null }
            val events = rows.mapNotNull { it.cal }.groupBy { it.id }.values.mapNotNull(::resolve)
            // Удалённое событие уже скрыто, но его удаление тоже может ждать отправки.
            val pending = rows.filter { it.outgoing && it.delivery != MessageDelivery.SENT }
            return GroupCalendar(
                events.sortedBy { it.id },
                pending.isNotEmpty(),
                pending.filter { it.delivery == MessageDelivery.FAILED }.map { it.id },
            )
        }

        /**
         * Операции предстоящих событий, которых не видел вступивший в [joinedAt]. Повторяем выигравшие операции
         * дословно: у остальных итог не меняется, а одновременная правка не теряется.
         */
        public fun missing(
            messages: List<ChatMessage>,
            joinedAt: Long,
            zone: ZoneId,
            today: LocalDate,
        ): List<CalendarChange> {
            // Повтор, который уже отправлен или стоит в очереди, делает операцию известной новичку.
            val rows = messages.filter { !it.deleted && it.cal != null }
            val known = rows.filter { it.createdAt > joinedAt }.mapNotNullTo(mutableSetOf()) { it.cal?.op }
            val changes = rows.mapNotNull { it.cal }.groupBy { it.id }
            return from(messages).upcoming(zone, today).flatMap { event -> winners(changes.getValue(event.id)) }
                .filter { it.op !in known }
        }

        /** Действия, определяющие название и дату. */
        private fun winners(changes: List<CalendarChange>): List<CalendarChange> = listOfNotNull(
            changes.filter { it.title != null }.maxWithOrNull(order),
            changes.filter { it.hasDate }.maxWithOrNull(order),
        ).distinct()

        /** Удаление имеет приоритет даже перед запоздалой правкой. */
        private fun resolve(changes: List<CalendarChange>): CalendarEvent? {
            if (changes.any { it.removed == true }) return null
            // Название и дата выбираются независимо, каждое по своей последней версии.
            val title = changes.filter { it.title != null }.maxWithOrNull(order)?.title ?: return null
            val date = changes.filter { it.hasDate }.maxWithOrNull(order) ?: return null
            return CalendarEvent(date.id, title, date.at, date.birthday, changes.maxOf { it.rev })
        }
    }
}
