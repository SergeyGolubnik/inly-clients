/*
 * ChatTimelineBuilderTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет ленту чата: разделители дней («Сегодня», «Вчера», дата без года в этом году и с годом в
 * прошлом), «Новые сообщения» перед первым непрочитанным, хвостик пузыря только у первого сообщения подряд с стороны,
 * порядок по времени, поиск по оригиналу и переводу (удалённые не ищутся) и формат длительности.
 * Зачем: лента «как в WhatsApp» — чистая функция; ошибка здесь сразу видна пользователю (ERR-0226, ERR-0232 iOS).
 * Связи: проверяет ChatTimelineBuilder, ChatFormat и RowContext.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.chat.presentation.ChatFormat
import chat.inly.messenger.features.communication.chat.presentation.ChatTimelineBuilder
import chat.inly.messenger.features.communication.chat.presentation.RowContext
import chat.inly.messenger.features.communication.chat.presentation.TimelineMarks
import chat.inly.messenger.features.communication.chat.presentation.toUi
import chat.inly.messenger.models.call.CallJournalEntry
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/** Тесты ленты чата. */
class ChatTimelineBuilderTest {
    /** Окружение: русский язык и UTC, чтобы сутки были предсказуемы. */
    private val context =
        RowContext(UiText.Raw("Аня"), Locale.forLanguageTag("ru"), ZoneOffset.UTC, maxFileBytes = MAX_BYTES)

    /** Сегодня образца: 26 октября 2026. */
    private val today = LocalDate.of(2026, 10, 26)

    /** Лента делится по дням: «Вчера», «Сегодня», дата этого года без года, прошлогодняя — с годом. */
    @Test
    fun daySeparatorsFollowTheCalendar() {
        // Дано: сообщения в разные дни.
        val messages = listOf(
            message("a", at(LocalDate.of(2025, 12, 31))),
            message("b", at(LocalDate.of(2026, 10, 12))),
            message("c", at(today.minusDays(1))),
            message("d", at(today)),
        )

        // Когда: лента собрана.
        val entries = ChatTimelineBuilder.entries(messages, context, TimelineMarks(), today)

        // Тогда: четыре разделителя; заголовки «Вчера» и «Сегодня» — ресурсами, даты — текстом без/с годом.
        val titles = entries.filterIsInstance<ChatEntry.Day>().map { it.title }
        assertEquals(4, titles.size)
        assertEquals(UiText.Res(R.string.chat_day_yesterday), titles[2])
        assertEquals(UiText.Res(R.string.chat_day_today), titles[3])
        // Даты этого года и прошлого.
        val october = (titles[1] as UiText.Raw).value
        assertTrue(october, october.contains("окт") && !october.contains("2026"))
        // Дата прошлого года — с годом.
        val december = (titles[0] as UiText.Raw).value
        assertTrue(december, december.contains("2025"))
    }

    /** «Новые сообщения» стоит перед первым непрочитанным, после разделителя дня. */
    @Test
    fun newMessagesMarkerSitsBeforeFirstUnread() {
        // Дано: прочитанное и два непрочитанных сообщения.
        val messages = listOf(
            message("a", at(today), outgoing = true),
            message("b", at(today).plus(1), outgoing = false),
            message("c", at(today).plus(2), outgoing = false),
        )

        // Когда: лента собрана с первым непрочитанным «b».
        val entries = ChatTimelineBuilder.entries(messages, context, TimelineMarks(firstUnreadId = "b"), today)

        // Тогда: день, a, маркер, b, c.
        assertEquals(
            listOf("day", "m-a", "new-messages", "m-b", "m-c"),
            entries.map { if (it is ChatEntry.Day) "day" else it.id },
        )
    }

    /** Хвостик — у первого пузыря подряд с одной стороны; смена стороны и разделитель начинают группу заново. */
    @Test
    fun tailOnlyOnFirstBubbleOfAStreak() {
        // Дано: два своих подряд, чужое, снова своё; на следующий день — своё.
        val messages = listOf(
            message("a", at(today), outgoing = true),
            message("b", at(today).plus(1), outgoing = true),
            message("c", at(today).plus(2), outgoing = false),
            message("d", at(today).plus(3), outgoing = true),
            message("e", at(today.plusDays(1)), outgoing = true),
        )

        // Когда: лента собрана.
        val rows = ChatTimelineBuilder.entries(messages, context, TimelineMarks(), today.plusDays(1))
            .filterIsInstance<ChatEntry.Message>().map { it.row }

        // Тогда: хвостик у a, c, d и e (новый день), но не у b.
        assertEquals(listOf(true, false, true, true, true), rows.map { it.showsTail })
    }

    /** Порядок по времени не зависит от порядка в списке; цитата находит исходное сообщение. */
    @Test
    fun sortedByTimeAndQuotesFindOriginal() {
        // Дано: ответ идёт раньше в списке, но позже по времени.
        val original = message("a", at(today), outgoing = false, text = "Привет")
        val reply = message("b", at(today).plus(10), outgoing = true, text = "Здравствуй").copy(replyTo = "a")

        // Когда: лента собрана.
        val rows = ChatTimelineBuilder.entries(listOf(reply, original), context, TimelineMarks(), today)
            .filterIsInstance<ChatEntry.Message>().map { it.row }

        // Тогда: порядок a, b; у b цитата «Аня: Привет».
        assertEquals(listOf("a", "b"), rows.map { it.id })
        assertEquals(UiText.Raw("Аня"), rows[1].quoteTitle)
        assertEquals(UiText.Raw("Привет"), rows[1].quoteText)
        assertEquals("a", rows[1].replyToId)
    }

    /** Закреплённое и подсвеченное сообщения помечены в данных строки. */
    @Test
    fun pinnedAndHighlightedAreMarkedOnRows() {
        // Два сообщения; первое закреплено, второе подсвечено.
        val messages = listOf(message("a", at(today)), message("b", at(today).plus(1)))
        val marks = TimelineMarks(pinnedIds = setOf("a"), highlightedId = "b")
        // Строки ленты.
        val rows = ChatTimelineBuilder.entries(messages, context, marks, today)
            .filterIsInstance<ChatEntry.Message>().map { it.row }
        assertTrue(rows[0].isPinned && !rows[0].highlighted)
        assertTrue(rows[1].highlighted && !rows[1].isPinned)
    }

    /** Поиск: по тексту без учёта регистра; удалённые и пустой запрос не находятся. */
    @Test
    fun searchMatchesText() {
        // Дано: сообщения с разными текстами.
        val messages = listOf(
            message("a", 1, text = "Встреча на вокзале"),
            message("b", 2, text = "Meet at the STATION"),
            message("c", 3, text = "Вокзал").copy(deleted = true),
            message("d", 4, text = "Другое"),
        )

        // Тогда: «вокзал» — только a (удалённая c не ищется); «station» — b; пустой запрос — ничего.
        assertEquals(listOf("a"), ChatTimelineBuilder.matching(messages, "вокзал").map { it.id })
        assertEquals(listOf("b"), ChatTimelineBuilder.matching(messages, "station").map { it.id })
        assertTrue(ChatTimelineBuilder.matching(messages, "  ").isEmpty())
    }

    /** Звонки встают в ленту между сообщениями по времени конца; неотвеченный — «Без ответа», с переводом — метка. */
    @Test
    fun callsAreMergedByTimeWithTailsPerSide() {
        // Дано: сообщение в 10:00, исходящий звонок с разговором в 10:05 и пропущенный входящий в 10:10.
        val morning = at(today) + 10 * 3600
        val messages = listOf(message("a", morning, outgoing = true))
        val calls = listOf(
            call("k1", outgoing = true, endedAt = morning + 300, seconds = 65),
            call("k2", outgoing = false, endedAt = morning + 600, seconds = null),
        )

        // Когда: лента собрана.
        val entries = ChatTimelineBuilder.entries(messages, context, TimelineMarks(), today, calls)

        // Тогда: день, сообщение, звонок, звонок; у второго звонка другая сторона — свой хвостик.
        assertEquals(listOf("Day", "Message", "Call", "Call"), entries.map { it.javaClass.simpleName })
        // Звонки ленты.
        val first = entries[2] as ChatEntry.Call
        val second = entries[3] as ChatEntry.Call
        assertEquals(UiText.Res(R.string.communication_chat_callOutgoing), first.title)
        assertEquals(UiText.Res(R.string.communication_recent_detail, "10:05", UiText.Raw("1:05")), first.detail)
        assertFalse(first.isMissed)
        assertEquals(UiText.Res(R.string.communication_chat_callIncoming), second.title)
        // Подпись без ответа.
        val notAnswered = UiText.Res(R.string.communication_recent_notAnswered)
        assertEquals(UiText.Res(R.string.communication_recent_detail, "10:10", notAnswered), second.detail)
        assertTrue(second.isMissed && second.showsTail)
    }

    /** Вложение-кружок помечается признаком и подписью «Видеосообщение»; обычное видео — нет (C-0054). */
    @Test
    fun videoNoteAttachmentIsMarkedAndLabelled() {
        // Дано: квадратное видео с признаком кружка и такое же без него.
        val note = ChatAttachment(
            kind = AttachmentKind.VIDEO,
            mime = VIDEO_MIME,
            size = MAX_BYTES,
            durationMs = 7_000,
            width = 400,
            height = 400,
            videoNote = true,
        )

        // Когда: оба вложения собраны для экрана.
        val noteUi = note.toUi()
        val videoUi = note.copy(videoNote = false).toUi()

        // Тогда: у кружка есть признак и своя подпись вида, у обычного видео — нет.
        assertTrue(noteUi.videoNote)
        assertEquals(UiText.Res(R.string.chat_videoNote_label), noteUi.kindTitle)
        assertFalse(videoUi.videoNote)
        assertEquals(UiText.Res(R.string.chat_attach_kindVideo), videoUi.kindTitle)
    }

    /** Длительность: минуты и секунды с ведущим нулём; отрицательная — ноль. */
    @Test
    fun durationFormat() {
        assertEquals("0:07", ChatFormat.duration(7_400))
        assertEquals("12:40", ChatFormat.duration(760_000))
        assertEquals("0:00", ChatFormat.duration(-5))
    }

    /** Время сообщения в поясе телефона. */
    @Test
    fun timeUsesZone() {
        // Дано: 12:30 UTC.
        val noonish = at(today) + 12 * 3600 + 30 * 60
        assertEquals("12:30", ChatFormat.time(noonish, Locale.forLanguageTag("ru"), ZoneOffset.UTC))
        assertEquals("15:30", ChatFormat.time(noonish, Locale.forLanguageTag("ru"), ZoneId.of("Europe/Moscow")))
    }

    /** Запись журнала звонков с контактом `c1`. */
    private fun call(id: String, outgoing: Boolean, endedAt: Long, seconds: Int?) =
        CallJournalEntry(id, "c1", outgoing, endedAt, seconds)

    /** Начало суток [day] в UTC, секунды Unix. */
    private fun at(day: LocalDate): Long = day.atStartOfDay(ZoneOffset.UTC).toEpochSecond()

    /** Чужое или своё сообщение в момент [createdAt]. */
    private fun message(id: String, createdAt: Long, outgoing: Boolean = false, text: String = "текст"): ChatMessage =
        ChatMessage(id = id, clientId = null, contactId = "c1", outgoing = outgoing, text = text, createdAt = createdAt)

    /** Значения тестов. */
    private companion object {
        /** Предел файла образца. */
        const val MAX_BYTES = 25L * 1024 * 1024

        /** Тип видео образца. */
        const val VIDEO_MIME = "video/mp4"
    }
}
