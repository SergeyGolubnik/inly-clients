/*
 * MessageSearchResultTest.kt
 * Inly Android · Тесты · Общение
 *
 * Что делает: проверяет поиск по сообщениям во всех чатах — свежие сверху, удалённые и чаты без контакта
 * пропускаются, предел `LIMIT`, фрагмент вокруг совпадения.
 * Зачем: C-0045 — поиск по всей локальной истории из списка чатов; логика 1:1 с iOS.
 * Связи: MessageSearchResult, ChatTimelineBuilder.matching.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chats.MessageSearchResult
import chat.inly.messenger.models.messages.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Поиск по сообщениям во всех чатах. */
class MessageSearchResultTest {
    /** Сообщение чата. */
    private fun message(id: String, chat: String, text: String, at: Long, deleted: Boolean = false) = ChatMessage(
        id = id,
        clientId = null,
        contactId = chat,
        outgoing = false,
        text = text,
        createdAt = at,
        deleted = deleted,
    )

    /** Совпадения из двух чатов, свежие сверху; удалённое и чат без контакта — нет. */
    @Test
    fun searchAcrossChats() {
        // Дано: два чата с совпадениями, удалённое сообщение и чат без имени.
        val chats = mapOf(
            "a" to listOf(
                message("a1", chat = "a", text = "Купить хлеб", at = 10),
                message("a2", chat = "a", text = "хлеб удалён", at = 30, deleted = true),
            ),
            "b" to listOf(message("b1", chat = "b", text = "ХЛЕБ свежий", at = 20)),
            "gone" to listOf(message("g1", chat = "gone", text = "хлеб", at = 40)),
        )
        val names = mapOf("a" to UiText.Raw("Анна"), "b" to UiText.Raw("Борис"))

        // Когда: ищем «хлеб» с пробелами по краям.
        val found = MessageSearchResult.search(chats, "  хлеб ", names::get)

        // Тогда: свежее сверху, удалённое и чат без контакта пропущены.
        assertEquals(listOf("b1", "a1"), found.map { it.id })
        assertEquals(listOf(UiText.Raw("Борис"), UiText.Raw("Анна")), found.map { it.title })
        assertTrue(MessageSearchResult.search(chats, "   ", names::get).isEmpty())
    }

    /** Не больше `LIMIT` результатов. */
    @Test
    fun limitOfResults() {
        // Дано: сообщений больше предела.
        val many = (0 until MessageSearchResult.LIMIT + 10).map { index ->
            message("m$index", chat = "a", text = "слово", at = index.toLong())
        }

        // Когда: ищем общее слово.
        val found = MessageSearchResult.search(mapOf("a" to many), "слово") { UiText.Raw("А") }

        // Тогда: ровно предел, самое свежее первым.
        assertEquals(MessageSearchResult.LIMIT, found.size)
        assertEquals("m${MessageSearchResult.LIMIT + 9}", found.first().id)
    }

    /** Фрагмент: короткий текст целиком, длинный — с «…» перед совпадением, переносы строк — пробелы. */
    @Test
    fun snippetAroundMatch() {
        // Короткий текст — целиком, перенос строки — пробел.
        assertEquals("Привет мир", MessageSearchResult.snippet("Привет\nмир", needle = "мир"))
        // Длинный — «…» и текст за LEAD_CHARS символов до совпадения.
        val long = "а".repeat(100) + " цель"
        val snippet = MessageSearchResult.snippet(long, needle = "Цель")
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("цель"))
        assertEquals(1 + MessageSearchResult.LEAD_CHARS + 4, snippet.length)
    }
}
