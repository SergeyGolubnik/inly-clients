// Поиск по сообщениям всех чатов на десктопе (C-0045): порядок, удалённые, чаты без имени, предел, фрагмент.
package chat.inly.desktop

import chat.inly.desktop.ui.MessageSearch
import chat.inly.messenger.models.messages.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageSearchTest {
    /** Сообщение чата [chat]. */
    private fun msg(id: String, chat: String, text: String, at: Long, deleted: Boolean = false) =
        ChatMessage(id = id, clientId = null, contactId = chat, outgoing = false, text = text, createdAt = at, deleted = deleted)

    @Test fun searchesAllChatsNewestFirst() {
        val chats = mapOf(
            "a" to listOf(msg("a1", "a", "Купить хлеб", 10), msg("a2", "a", "хлеб удалён", 30, deleted = true)),
            "b" to listOf(msg("b1", "b", "ХЛЕБ свежий", 20)),
            "gone" to listOf(msg("g1", "gone", "хлеб", 40)),
        )
        val names = mapOf("a" to "Анна", "b" to "Борис")
        val found = MessageSearch.search(chats, "  хлеб ", names::get)
        assertEquals(listOf("b1", "a1"), found.map { it.id })
        assertTrue(MessageSearch.search(chats, "  ", names::get).isEmpty())
    }

    @Test fun limitsResults() {
        val many = (0 until MessageSearch.LIMIT + 10).map { msg("m$it", "a", "слово", it.toLong()) }
        assertEquals(MessageSearch.LIMIT, MessageSearch.search(mapOf("a" to many), "слово") { "А" }.size)
    }

    @Test fun snippetCutsBeforeMatch() {
        assertEquals("Привет мир", MessageSearch.snippet("Привет\nмир", "мир"))
        val snippet = MessageSearch.snippet("а".repeat(100) + " цель", "Цель")
        assertTrue(snippet.startsWith("…"))
        assertEquals(1 + MessageSearch.LEAD_CHARS + 4, snippet.length)
    }
}
