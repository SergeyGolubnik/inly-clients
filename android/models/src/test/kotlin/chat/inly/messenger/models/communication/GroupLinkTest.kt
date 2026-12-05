/*
 * GroupLinkTest.kt
 * Inly Android · Models · Тесты · Общение
 *
 * Что делает: проверяет разбор ссылки группы `https://inly.chat/g/<код>` и `inly://g/<код>`: код приводится к
 * каноническому виду, ссылка приглашения в контакт `/c/` группой не считается, чужая схема, чужой хост и лишние
 * сегменты пути — `null`.
 * Зачем: по этой функции приложение решает, открыть вступление в группу (C-0051) или «Добавить в контакты?»;
 * ошибка здесь открывает не тот экран или молча ничего.
 * Связи: InviteLinkParser.groupCodeFromUri; вызывает InviteIntents.groupCodeOf (:app).
 */

package chat.inly.messenger.models.communication

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Тесты разбора ссылки группы. */
class GroupLinkTest {
    /** Ссылка `https://inly.chat/g/<код>` даёт канонический код; регистр, дефис и O/I/L приводятся. */
    @Test
    fun httpsGroupLinkGivesCode() {
        assertEquals("ABCD2345", InviteLinkParser.groupCodeFromUri("https", "inly.chat", listOf("g", "abcd-2345")))
        assertEquals("ABCD2345", InviteLinkParser.groupCodeFromUri("HTTPS", "INLY.CHAT", listOf("G", "ABCD2345")))
        assertEquals("01234567", InviteLinkParser.groupCodeFromUri("https", "www.inly.chat", listOf("g", "OI234567")))
    }

    /** Запасная схема `inly://g/<код>`: хост — `g`, код — единственный сегмент. */
    @Test
    fun appSchemeGroupLinkGivesCode() {
        assertEquals("ABCD2345", InviteLinkParser.groupCodeFromUri("inly", "g", listOf("ABCD2345")))
        assertNull(InviteLinkParser.groupCodeFromUri("inly", "g", listOf("ABCD2345", "extra")))
    }

    /** Не ссылка группы: контактное приглашение, чужой хост, чужой путь и короткий код. */
    @Test
    fun otherLinksAreNotGroupLinks() {
        assertNull(InviteLinkParser.groupCodeFromUri("https", "inly.chat", listOf("c", "ABCD2345")))
        assertNull(InviteLinkParser.groupCodeFromUri("https", "example.com", listOf("g", "ABCD2345")))
        assertNull(InviteLinkParser.groupCodeFromUri("https", "inly.chat", listOf("g", "ABCD2345", "extra")))
        assertNull(InviteLinkParser.groupCodeFromUri("https", "inly.chat", listOf("g", "ABCD")))
        assertNull(InviteLinkParser.groupCodeFromUri("inly", "c", listOf("ABCD2345")))
    }
}
