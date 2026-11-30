/*
 * InstallReferrerInviteTest.kt
 * Inly Android · Services · Тесты
 *
 * Что делает: проверяет разбор кода приглашения из строки Install Referrer (C-0044).
 */

package chat.inly.messenger.services.communication

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InstallReferrerInviteTest {
    @Test
    fun takesInviteCode() {
        assertEquals("7K2M9QXA", InstallReferrerInvite.codeOf("invite=7K2M9QXA"))
        assertEquals("7K2M9QXA", InstallReferrerInvite.codeOf("utm_source=x&invite=7k2m-9qxa"))
        assertEquals("7K2M9QXA", InstallReferrerInvite.codeOf("invite=7K2M%2D9QXA"))
    }

    @Test
    fun ignoresOrganicAndJunk() {
        assertNull(InstallReferrerInvite.codeOf("utm_source=google-play&utm_medium=organic"))
        assertNull(InstallReferrerInvite.codeOf(""))
        assertNull(InstallReferrerInvite.codeOf("invite=<script>"))
        assertNull(InstallReferrerInvite.codeOf("invite=ABCDEFGI"))
    }
}
