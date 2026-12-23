/*
 * GroupCalendarTest.kt
 * Inly Android · Models · Тесты
 *
 * Что делает: проверяет слияние событий, дни рождения, пояса, форму и расчёт напоминаний.
 * Зачем: iOS и Android должны одинаково разрешать одновременные правки, а дата рождения не должна сдвигаться.
 * Связи: GroupCalendar, CalendarChange, EventDraft, ReminderPlan; парные проверки — CalendarTests.swift.
 */

package chat.inly.messenger.models.calendar

import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Правила календаря без сервисов и экрана. */
class GroupCalendarTest {
    /** Пояс без перевода часов. */
    private val moscow = ZoneId.of("Europe/Moscow")

    /** Пояс с переводом часов. */
    private val berlin = ZoneId.of("Europe/Berlin")

    /** 24 декабря 2026, 19:00 в Москве. */
    private val evening = 1_798_128_000L

    /** Строка истории с действием [change]. */
    private fun row(change: CalendarChange, at: Long = 1, outgoing: Boolean = false, state: MessageDelivery = SENT) =
        ChatMessage(change.op, null, "g:g1", outgoing, createdAt = at, cal = change, delivery = state)

    /** Секунды местного времени. */
    private fun ZoneId.at(text: String): Long = LocalDateTime.parse(text).atZone(this).toEpochSecond()

    /** Перенос и новое название, сделанные одновременно, сохраняются оба при любом порядке. */
    @Test
    fun concurrentEditsOfDifferentFieldsMerge() {
        // Все видят одно исходное событие.
        val add = CalendarChange.event(" Ужин ", evening)
        val event = GroupCalendar.from(listOf(row(add))).events.single()
        assertEquals("Ужин", event.title)
        // Один уточняет название, второй переносит время.
        val rename = checkNotNull(event.edit("Ужин у мамы", evening, null))
        val move = checkNotNull(event.edit("Ужин", evening + 3600, null))
        assertNull(rename.at)
        assertNull(move.title)
        // Доставка повторяет действие и меняет порядок.
        val rows = listOf(row(add), row(rename), row(move), row(move))
        val merged = GroupCalendar.from(rows)
        assertEquals(merged, GroupCalendar.from(rows.reversed()))
        assertEquals(event.copy(title = "Ужин у мамы", at = evening + 3600, rev = 2), merged.events.single())
        assertNull(event.edit("Ужин ", evening, null))
    }

    /** Равные версии одного поля различает действие, удаление окончательно. */
    @Test
    fun tiesAndRemoval() {
        // Две правки одного поля с одной версией.
        val add = CalendarChange.event("A", evening)
        val event = GroupCalendar.from(listOf(row(add))).events.single()
        val edits = listOf("B", "C").map { checkNotNull(event.edit(it, evening, null)) }
        val rows = edits.map { row(it) } + row(add)
        assertEquals(edits.maxBy { it.op }.title, GroupCalendar.from(rows).events.single().title)
        assertEquals(GroupCalendar.from(rows), GroupCalendar.from(rows.reversed()))
        // Правка новее удаления событие не возвращает.
        val late = checkNotNull(event.copy(rev = 9).edit("D", evening, null))
        assertTrue(GroupCalendar.from(rows + row(event.remove()) + row(late)).events.isEmpty())
        assertTrue(GroupCalendar.from(listOf(row(edits.first()))).events.isEmpty())
    }

    /** Без сети видны и событие, и ожидание, в том числе у удаления. */
    @Test
    fun pendingAndFailed() {
        // Удаление ещё не ушло.
        val add = CalendarChange.event("A", evening)
        val remove = GroupCalendar.from(listOf(row(add))).events.single().remove()
        val result = GroupCalendar.from(listOf(row(add), row(remove, outgoing = true, state = MessageDelivery.FAILED)))
        assertTrue(result.events.isEmpty() && result.pending)
        assertEquals(listOf(remove.op), result.failedIds)
    }

    /** Момент общий, местный день у каждого свой, дата рождения одна. */
    @Test
    fun zonesMoveEventsButNotBirthdays() {
        // Один момент и одна календарная дата.
        val event = CalendarEvent("e", "Звонок", evening, null, 1)
        val birthday = CalendarEvent("b", "Аня", null, BirthDate(12, 25), 1)
        val today = LocalDate.of(2026, 12, 24)
        assertEquals(LocalDate.of(2026, 12, 24), event.day(moscow, today))
        assertEquals(LocalDate.of(2026, 12, 25), event.day(ZoneId.of("Pacific/Auckland"), today))
        for (zone in listOf(moscow, ZoneId.of("Pacific/Auckland"), ZoneId.of("America/Los_Angeles"))) {
            assertEquals(LocalDate.of(2026, 12, 25), birthday.day(zone, today))
        }
    }

    /** Сегодняшнее остаётся предстоящим до конца дня, день рождения переходит на следующий год. */
    @Test
    fun upcomingAndPast() {
        // Два события и два дня рождения вокруг 24 декабря.
        val changes = listOf(
            CalendarChange.event("Сегодня", evening),
            CalendarChange.event("Вчера", evening - 86_400),
            CalendarChange.birthday("Аня", BirthDate(12, 24, 1986)),
            CalendarChange.birthday("Боря", BirthDate(12, 23)),
        )
        // День просмотра — 24 декабря.
        val calendar = GroupCalendar.from(changes.map { row(it) })
        val today = LocalDate.of(2026, 12, 24)
        assertEquals(listOf("Аня", "Сегодня", "Боря"), calendar.upcoming(moscow, today).map { it.title })
        assertEquals(listOf("Вчера"), calendar.past(moscow, today).map { it.title })
    }

    /** 29 февраля в невисокосный год — 28 февраля, возраст считается по году. */
    @Test
    fun leapDay() {
        // Дата существует только в високосный год.
        val date = BirthDate(2, 29, 2000)
        assertTrue(date.valid && date.isLeapDay && BirthDate(2, 29).valid)
        assertEquals(LocalDate.of(2027, 2, 28), date.next(LocalDate.of(2027, 1, 1)))
        assertEquals(LocalDate.of(2028, 2, 29), date.next(LocalDate.of(2027, 3, 1)))
        assertEquals(LocalDate.of(2028, 2, 29), date.next(LocalDate.of(2028, 2, 29)))
        assertEquals(27, date.age(LocalDate.of(2027, 2, 28)))
        assertNull(BirthDate(2, 29).age(LocalDate.of(2027, 2, 28)))
        assertNull(date.age(LocalDate.of(2000, 2, 29)))
        for (bad in listOf(BirthDate(2, 29, 2001), BirthDate(2, 30), BirthDate(13, 1), BirthDate(1, 1, 1899))) {
            assertFalse(bad.valid)
        }
    }

    /** Граница контракта: одно действие, один вид даты, верные пределы. */
    @Test
    fun validation() {
        // Верное создание и его испорченные варианты.
        val event = CalendarChange.event("A", evening)
        assertTrue(event.valid)
        // Каждый вариант нарушает одно правило.
        val broken = listOf(
            event.copy(id = "x"), event.copy(rev = 0), event.copy(title = null), event.copy(at = null),
            event.copy(title = " "), event.copy(title = " A"), event.copy(title = "a".repeat(121)),
            event.copy(at = 0), event.copy(at = CalendarChange.MAX_AT + 1), event.copy(birthday = BirthDate(1, 1)),
            event.copy(removed = true), event.copy(rev = 2, removed = false),
            event.copy(rev = 1, title = null, at = null, removed = true),
        )
        for (change in broken) assertFalse(change.toString(), change.valid)
        assertTrue(event.copy(rev = 2, title = null, at = null, removed = true).valid)
        assertTrue(event.copy(rev = 2, title = null).valid)
    }

    /** Новичку повторяем выигравшие операции предстоящих событий, и только один раз. */
    @Test
    fun missingForNewMember() {
        // Событие впереди переименовано, другое уже прошло.
        val today = LocalDate.of(2026, 12, 20)
        val add = CalendarChange.event("A", evening)
        val event = GroupCalendar.from(listOf(row(add))).events.single()
        val rename = checkNotNull(event.edit("B", evening, null))
        val past = CalendarChange.event("Прошло", evening - 10 * 86_400)
        val rows = listOf(row(add, 10), row(rename, 20), row(past, 10))
        assertEquals(listOf(rename, add), GroupCalendar.missing(rows, 30, moscow, today))
        assertEquals(listOf(add), GroupCalendar.missing(rows, 15, moscow, today))
        assertTrue(GroupCalendar.missing(rows, 5, moscow, today).isEmpty())
        // Повтор делает операции известными, итог не меняется.
        val again = rows + row(add, 40) + row(rename, 41)
        assertTrue(GroupCalendar.missing(again, 30, moscow, today).isEmpty())
        assertEquals(GroupCalendar.from(rows).events, GroupCalendar.from(again).events)
    }

    /** Форма не трогает неизменённые поля и повторяющийся осенью час. */
    @Test
    fun draft() {
        // Новое событие встаёт на ближайший целый час.
        val fresh = EventDraft.new(isBirthday = false, now = evening + 100, zone = moscow)
        assertEquals(LocalDateTime.parse("2026-12-24T20:00"), fresh.start)
        assertNull(fresh.save())
        // Название обрезано, время местное.
        val saved = checkNotNull(fresh.copy(title = " Ёлка ").save())
        assertEquals(evening + 3600, saved.event.at)
        assertEquals("Ёлка", saved.change?.title)
        assertNull(fresh.copy(isBirthday = true, title = "Аня").save())
        // У дня рождения момента нет.
        val birthday = checkNotNull(fresh.copy(isBirthday = true, title = "Аня", birthday = BirthDate(2, 29)).save())
        assertNull(birthday.change?.at)
        // 25 октября 2026 в Берлине 02:30 бывает дважды, событие стоит на втором.
        val second = berlin.at("2026-10-25T02:30") + 3600
        val source = CalendarEvent(saved.event.id, "Смена", second, null, 3)
        val renamed = EventDraft.of(source, 0, berlin).copy(title = "Ночь").save(source.copy(rev = 7))
        assertNull(renamed?.change?.at)
        assertEquals(8, renamed?.change?.rev)
        assertNull(checkNotNull(EventDraft.of(source, 0, berlin).save(source)).change)
    }

    /** Напоминания по местному времени, без повторов и для действующих групп. */
    @Test
    fun reminders() {
        // У события напоминание за час, у дня рождения накануне.
        val event = CalendarChange.event("Ужин", evening)
        val birthday = CalendarChange.birthday("Аня", BirthDate(12, 25))
        val chats = mapOf("g:g1" to listOf(row(event), row(birthday)))
        val choices = mapOf(
            CalendarReminder.key("g:g1", event.id) to CalendarReminder.HOUR,
            CalendarReminder.key("g:g1", birthday.id) to CalendarReminder.DAY,
        )
        val plan = { now: Long, zone: ZoneId, groups: Set<String> ->
            ReminderPlan.of(chats, choices, groups, now, zone)
        }
        val active = setOf("g:g1")
        // Накануне в 9:00 по местному времени, поэтому в другом поясе момент другой.
        assertEquals(moscow.at("2026-12-24T09:00"), plan(evening - 86_400, moscow, active).nextAt)
        assertEquals(berlin.at("2026-12-24T09:00"), plan(evening - 86_400, berlin, active).nextAt)
        // За час до события приходит только оно: утреннее уже отмечено.
        val morning = plan(moscow.at("2026-12-24T09:05"), moscow, active)
        val first = morning.due(emptySet(), moscow).single()
        assertEquals("Аня", first.event.title)
        assertEquals(evening - 3600, morning.nextAt)
        // Прошла минута напоминания о событии.
        val later = plan(evening - 3500, moscow, active)
        assertEquals("Ужин", later.due(setOf(first.mark), moscow).single().event.title)
        assertTrue(plan(evening + 7200, moscow, active).due(setOf(first.mark), moscow).isEmpty())
        assertTrue(plan(evening - 3500, moscow, emptySet()).reminders.isEmpty())
        // Выбор прошедшего момента помечает его показанным, перенос события даёт новую отметку.
        val saved = CalendarEvent(event.id, "Ужин", evening, null, 1)
        val passed = ReminderPlan.passed("g:g1", saved, CalendarReminder.HOUR, evening - 60, moscow)
        assertTrue(passed.contains(later.reminders.first { it.event.id == event.id }.mark))
        // Перенос события даёт новую отметку.
        val moved = ReminderPlan.passed("g:g1", saved.copy(at = evening + 60), CalendarReminder.HOUR, evening, moscow)
        assertTrue(passed.intersect(moved).isEmpty())
    }

    /** Сокращение. */
    private companion object {
        /** Подтверждённая доставка. */
        val SENT = MessageDelivery.SENT
    }
}
