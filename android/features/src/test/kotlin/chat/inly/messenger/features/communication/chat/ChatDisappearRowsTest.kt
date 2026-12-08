/*
 * ChatDisappearRowsTest.kt
 * Inly Android · Features · Тесты · Общение · Чат
 *
 * Что делает: проверяет строки исчезающих сообщений (C-0068): сервисную строку таймера в ленте (свою, чужую
 * в личном чате), значок ⏱ у времени исчезающего пузыря и цитату «Сообщение исчезло» на пропавший ответ.
 * Зачем: срок и автор строки собираются из `disappearSet` и окружения — ошибка здесь сразу видна в ленте.
 * Связи: проверяет ChatTimelineBuilder, ServiceLine и ChatRowBuilder.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.features.communication.chat.presentation.ChatTimelineBuilder
import chat.inly.messenger.features.communication.chat.presentation.DisappearLabels
import chat.inly.messenger.features.communication.chat.presentation.RowContext
import chat.inly.messenger.features.communication.chat.presentation.TimelineMarks
import chat.inly.messenger.models.messages.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/** Тесты строк исчезающих сообщений. */
class ChatDisappearRowsTest {
    /** Окружение: русский язык, UTC и собеседник «Аня», чтобы тексты были предсказуемы. */
    private val context =
        RowContext(UiText.Raw("Аня"), Locale.forLanguageTag("ru"), ZoneOffset.UTC, maxFileBytes = MAX_BYTES)

    /** Сегодня образца: 7 декабря 2026. */
    private val today = LocalDate.of(2026, 12, 7)

    /** Своя сервисная строка «включил на 1 день»: после разделителя дня, с названным сроком, поиском не находится. */
    @Test
    fun myTimerLineShowsDuration() {
        // Дано: своя строка таймера на сутки.
        val line = service("t1", outgoing = true, seconds = DisappearLabels.DAY)

        // Когда: лента собрана.
        val entries = ChatTimelineBuilder.entries(listOf(line), context, TimelineMarks(), today)

        // Тогда: разделитель дня и сервисная строка с текстом «Ты включил(а)…: 1 день».
        assertEquals(listOf("Day", "Service"), entries.map { it.javaClass.simpleName })
        // Сервисная строка — вторая в ленте.
        val shown = entries[1] as ChatEntry.Service
        assertEquals("s-t1", shown.id)
        assertEquals(UiText.Res(R.string.chat_disappear_onYou, UiText.Res(R.string.chat_disappear_day)), shown.text)
        // Поиск сервисную строку не находит: текста у неё нет.
        assertTrue(ChatTimelineBuilder.matching(listOf(line), "исчеза").isEmpty())
    }

    /** Чужая строка «выключил» в личном чате называет собеседника. */
    @Test
    fun peerOffLineNamesPeer() {
        // Дано: чужая строка таймера с выключением.
        val line = service("t2", outgoing = false, seconds = 0)

        // Когда: лента собрана.
        val shown = ChatTimelineBuilder.entries(listOf(line), context, TimelineMarks(), today)
            .filterIsInstance<ChatEntry.Service>().single()

        // Тогда: «Аня выключила исчезающие сообщения».
        assertEquals(UiText.Res(R.string.chat_disappear_offPeer, UiText.Raw("Аня")), shown.text)
    }

    /** У исчезающего пузыря время со значком ⏱; у изменённого — тот же значок перед «изменено». */
    @Test
    fun vanishableBubbleShowsTimerMark() {
        // Дано: сообщение с таймером сутки, отправленное в 10:00.
        val bubble = message("m1", at(today) + TEN_HOURS, disappearS = DisappearLabels.DAY)

        // Тогда: у времени значок таймера.
        assertEquals(UiText.Raw("⏱ 10:00"), rowOf(bubble).meta)
        // Изменённое сообщение — значок перед временем, затем «изменено».
        val edited = rowOf(bubble.copy(editedAt = at(today) + TEN_HOURS + MINUTE))
        assertEquals(UiText.Res(R.string.chat_message_metaEdited, "⏱ 10:00"), edited.meta)
    }

    /** Ответ на исчезнувшее сообщение исчезающего чата — «Сообщение исчезло»; в обычном чате цитаты нет. */
    @Test
    fun replyToVanishedShowsVanishedQuote() {
        // Дано: ответ на пропавшее сообщение исчезающего чата и такой же ответ без таймера.
        val vanished = message("m2", at(today) + MINUTE, disappearS = DisappearLabels.DAY, replyTo = GONE)
        val plain = message("m3", at(today) + 2 * MINUTE, replyTo = GONE)

        // Тогда: у исчезающего — цитата без заголовка, ведущая к пропавшему id.
        val shown = rowOf(vanished)
        assertEquals(UiText.Res(R.string.chat_message_vanished), shown.quoteText)
        assertNull(shown.quoteTitle)
        assertEquals(GONE, shown.replyToId)
        // Без таймера у самого сообщения цитаты нет, как раньше.
        val older = rowOf(plain)
        assertNull(older.quoteText)
        assertNull(older.replyToId)
    }

    /** Строка пузыря по сообщению: цитата ищется в ленте того же чата. */
    private fun rowOf(bubble: ChatMessage): ChatMessageRow =
        ChatTimelineBuilder.entries(listOf(bubble), context, TimelineMarks(), today)
            .filterIsInstance<ChatEntry.Message>().single().row

    /** Обычное сообщение в момент [createdAt]: срок исчезания и ответ — по параметрам. */
    private fun message(
        id: String,
        createdAt: Long,
        disappearS: Int? = null,
        replyTo: String? = null,
    ): ChatMessage = ChatMessage(
        id = id,
        clientId = null,
        contactId = CONTACT,
        outgoing = true,
        text = "текст",
        createdAt = createdAt,
        replyTo = replyTo,
        disappearS = disappearS,
    )

    /** Сервисная строка таймера в начале сегодняшнего дня: без текста, с новым сроком [seconds]. */
    private fun service(id: String, outgoing: Boolean, seconds: Int): ChatMessage = ChatMessage(
        id = id,
        clientId = null,
        contactId = CONTACT,
        outgoing = outgoing,
        createdAt = at(today),
        disappearSet = seconds,
    )

    /** Начало суток [day] в UTC, секунды Unix. */
    private fun at(day: LocalDate): Long = day.atStartOfDay(ZoneOffset.UTC).toEpochSecond()

    /** Значения тестов. */
    private companion object {
        /** Предел файла образца. */
        const val MAX_BYTES = 25L * 1024 * 1024

        /** Контакт образца. */
        const val CONTACT = "c1"

        /** Id исчезнувшего сообщения, на которое отвечали. */
        const val GONE = "gone"

        /** Час и минута в секундах: время сообщения в 10:00. */
        const val TEN_HOURS = 10L * 3_600

        /** Минута в секундах. */
        const val MINUTE = 60L
    }
}
