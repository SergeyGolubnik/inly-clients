/*
 * ChatMentionTest.kt
 * Inly Android · Models · Тесты · Сообщения
 *
 * Что делает: проверяет правила разметки упоминаний (C-0052): годный отрезок, сдвиг после обрезки, перенос в
 * изменённый текст, «упомянут ли участник».
 * Зачем: неверный отрезок у получателя подсветил бы не то или уронил бы экран (выход за границу строки).
 * Связи: ChatMention, ChatMessage.mentions.
 */

package chat.inly.messenger.models.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты упоминаний. */
class ChatMentionTest {
    private val text = "Привет, @Боря и @Вера!"
    private val bob = ChatMention("b", 8, 5)
    private val vera = ChatMention("v", 16, 5)

    @Test
    fun `годные — внутри текста, с собаки, без пересечений, по порядку`() {
        val outside = ChatMention("y", 20, 9)
        val noAt = ChatMention("x", 0, 3)
        val inside = ChatMention("z", 9, 2)
        val short = ChatMention("w", 8, 1)
        val bad = listOf(noAt, outside, inside, short)
        assertEquals(listOf(bob, vera), ChatMention.valid(text, listOf(vera) + bad + bob))
        assertEquals(emptyList<ChatMention>(), ChatMention.valid(null, listOf(bob)))
    }

    @Test
    fun `сдвиг после обрезки и перенос при правке`() {
        assertEquals(listOf(bob), ChatMention.valid(text, ChatMention.shifted(listOf(bob.copy(offset = 10)), 2)))
        val edited = "@Вера, а @Боря?"
        assertEquals(listOf(ChatMention("b", 9, 5)), ChatMention.carried(text, edited, listOf(bob)))
        assertEquals(emptyList<ChatMention>(), ChatMention.carried(text, "никого", listOf(bob, vera)))
    }

    @Test
    fun `упомянут ли участник — без учёта регистра, удалённое без упоминаний`() {
        val message = ChatMessage(
            id = "1",
            clientId = null,
            contactId = "g:1",
            outgoing = false,
            text = text,
            createdAt = 1,
            mentions = listOf(bob.copy(memberId = "AB")),
        )
        assertTrue(message.mentions("ab"))
        assertFalse(message.mentions(null))
        assertFalse(message.copy(deleted = true).mentions("ab"))
    }
}
