/*
 * AvatarInitialsTest.kt
 * Inly Android · Services · Тесты · Общение
 *
 * Что делает: проверяет инициалы аватара: до двух первых букв слов, прописными; лишние пробелы и знаки не мешают,
 * пустое имя — пустые инициалы.
 * Зачем: кружок без фото в «Чатах» и в профиле читается по инициалам (как на iOS, `InlyAvatar.initials`).
 * Связи: проверяет AvatarInitials из :models.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.models.communication.AvatarInitials
import org.junit.Assert.assertEquals
import org.junit.Test

/** Тесты инициалов. */
class AvatarInitialsTest {
    /** Два слова — две буквы, три слова — только две первые. */
    @Test
    fun takesFirstTwoWords() {
        // Тогда: разные имена.
        assertEquals("АИ", AvatarInitials.of("Анна Иванова"))
        assertEquals("AB", AvatarInitials.of("anna  b. cole"))
        assertEquals("М", AvatarInitials.of("  мама "))
        assertEquals("张", AvatarInitials.of("张伟"))
    }

    /** Без букв — пустая строка. */
    @Test
    fun emptyWhenNoLetters() {
        // Тогда: пустое имя и одни знаки.
        assertEquals("", AvatarInitials.of(""))
        assertEquals("", AvatarInitials.of("  - . "))
    }
}
