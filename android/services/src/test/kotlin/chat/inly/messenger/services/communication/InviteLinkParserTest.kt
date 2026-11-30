/*
 * InviteLinkParserTest.kt
 * Inly Android · Services · Тесты · Общение
 *
 * Что делает: проверяет разбор кодов и ссылок приглашений: `https://inly.chat/c/<код>`, `inly://c/<код>`, ручной
 * ввод «XXXX-XXXX», нормализацию (O → 0, I и L → 1, регистр, дефис, пробелы), отказ на чужом и на визитке `/u/<id>`.
 * Зачем: QR, ссылка из интента и ручной ввод идут через один разбор; ошибка здесь — «не тот код» у каждого.
 * Связи: проверяет InviteLinkParser из :models; правила кода — GlassesVoice `backend/lib/invite-code.mjs`.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.models.communication.InviteLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Тесты разбора кодов и ссылок. */
class InviteLinkParserTest {
    /** Код образца контракта. */
    private val code = "7K2M9QXA"

    /** Ссылка `https` главного хоста и `www` дают код; регистр хоста и пути не важен. */
    @Test
    fun httpsLinkGivesCode() {
        // Тогда: оба хоста и разный регистр.
        assertEquals(code, InviteLinkParser.codeFromText("https://inly.chat/c/7K2M9QXA"))
        assertEquals(code, InviteLinkParser.codeFromText("https://www.inly.chat/c/7k2m9qxa"))
        assertEquals(code, InviteLinkParser.codeFromUri("HTTPS", "Inly.Chat", listOf("C", "7K2M9QXA")))
    }

    /** Запасная схема: хост `c`, код — единственный сегмент. */
    @Test
    fun appSchemeGivesCode() {
        // Тогда: `inly://c/<код>` и в тексте, и по частям.
        assertEquals(code, InviteLinkParser.codeFromText("inly://c/7K2M9QXA"))
        assertEquals(code, InviteLinkParser.codeFromUri("inly", "c", listOf("7K2M9QXA")))
        assertNull(InviteLinkParser.codeFromUri("inly", "c", emptyList()))
        assertNull(InviteLinkParser.codeFromUri("inly", "call", listOf("7K2M9QXA")))
    }

    /** Запрос и якорь ссылки не мешают. */
    @Test
    fun queryAndFragmentAreIgnored() {
        // Тогда: код читается из ссылки с хвостом.
        assertEquals(code, InviteLinkParser.codeFromText("https://inly.chat/c/7K2M9QXA?utm_source=qr#top"))
    }

    /** Ручной ввод: дефис, пробелы, строчные и похожие символы. */
    @Test
    fun manualInputIsNormalized() {
        // Тогда: «XXXX-XXXX», со строчными и пробелами, O → 0, I и L → 1.
        assertEquals(code, InviteLinkParser.codeFromText("7K2M-9QXA"))
        assertEquals(code, InviteLinkParser.codeFromText("  7k2m 9qxa \n"))
        assertEquals("00111100", InviteLinkParser.normalize("OOIILL-OO"))
        assertEquals("11110000", InviteLinkParser.normalize("IiLl-oOoO"))
    }

    /** Чужие ссылки, короткие и длинные коды, недопустимые символы — не код. */
    @Test
    fun foreignInputIsRejected() {
        // Тогда: ничего не распознаётся.
        assertNull(InviteLinkParser.codeFromText("https://example.com/c/7K2M9QXA"))
        assertNull(InviteLinkParser.codeFromText("https://inly.chat/x/7K2M9QXA"))
        assertNull(InviteLinkParser.codeFromText("https://inly.chat/c/7K2M9QXA/extra"))
        assertNull(InviteLinkParser.codeFromText("http://inly.chat/c/7K2M9QXA"))
        assertNull(InviteLinkParser.codeFromText("7K2M9QX"))
        assertNull(InviteLinkParser.codeFromText("7K2M9QXAB"))
        assertNull(InviteLinkParser.codeFromText("7K2M9QXU"))
        assertNull(InviteLinkParser.codeFromText(""))
        assertNull(InviteLinkParser.codeFromText("hello"))
    }

    /** С3 (F03) · Личная визитка `/u/<id>` (ADR-041): приглашением не считается — код не выдаётся и не гасится. */
    @Test
    fun `С3 визитка не приглашение`() {
        // Тогда: ни `https`, ни запасная схема визитки кода не дают.
        assertNull(InviteLinkParser.codeFromText("https://inly.chat/u/5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f"))
        assertNull(InviteLinkParser.codeFromUri("https", "inly.chat", listOf("u", "c1")))
        assertNull(InviteLinkParser.codeFromText("inly://u/c1"))
        assertNull(InviteLinkParser.codeFromUri("inly", "u", listOf("c1")))
        // А ссылка приглашения по-прежнему читается.
        assertEquals(code, InviteLinkParser.codeFromText("https://inly.chat/c/7K2M9QXA"))
        assertEquals(code, InviteLinkParser.codeFromText("inly://c/7K2M9QXA"))
    }

    /** Код для глаз делится дефисом пополам; чужая длина возвращается как есть. */
    @Test
    fun displayInsertsDash() {
        // Тогда: «XXXX-XXXX».
        assertEquals("7K2M-9QXA", InviteLinkParser.display(code))
        assertEquals("abc", InviteLinkParser.display("abc"))
    }
}
