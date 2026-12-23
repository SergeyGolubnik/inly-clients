/*
 * GroupEvents.kt
 * Inly Android · Services · Группы
 *
 * Что делает: находит события календаря, которых ещё не видел новый участник группы.
 * Зачем: сервер не отдаёт новичку прежние сообщения, поэтому события ему повторяет любой участник (ADR-103).
 * Связи: GroupCalendar.missing, GroupMember.joinedAt, ChatCalendar, календарь десктопа.
 */

package chat.inly.messenger.services.groups

import chat.inly.messenger.models.calendar.CalendarChange
import chat.inly.messenger.models.calendar.GroupCalendar
import chat.inly.messenger.models.messages.ChatMessage
import java.time.Instant
import java.time.ZoneId

/** Операции предстоящих событий, которых не видел последний вступивший участник; [now] — секунды Unix. */
public fun GroupEntry.missingEvents(messages: List<ChatMessage>, now: Long, zone: ZoneId): List<CalendarChange> {
    // Себя не считаем: свои события я вижу.
    val joinedAt = members.filterNot { it.me }.maxOfOrNull { it.joinedAt } ?: return emptyList()
    return GroupCalendar.missing(messages, joinedAt, zone, Instant.ofEpochSecond(now).atZone(zone).toLocalDate())
}
