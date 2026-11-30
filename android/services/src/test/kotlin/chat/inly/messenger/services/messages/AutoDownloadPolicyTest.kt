/*
 * AutoDownloadPolicyTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет правила автозагрузки «как в WhatsApp»: фото и голосовые — всегда, видео и документы — по
 * Wi‑Fi, «никогда» и «всегда» от сети не зависят; голосовые не настраиваются.
 * Зачем: ADR-0037 iOS; ошибка здесь — гигабайты по мобильной сети или голосовое, которое не скачалось само.
 * Связи: проверяет AutoDownloadPolicy и AutoDownloadRule.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.AutoDownloadPolicy
import chat.inly.messenger.models.messages.AutoDownloadRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты автозагрузки. */
class AutoDownloadPolicyTest {
    /** По умолчанию: фото и голосовые всегда, видео и документы только по Wi‑Fi. */
    @Test
    fun defaultsFollowWhatsApp() {
        // Дано: правила по умолчанию.
        val policy = AutoDownloadPolicy()

        // Тогда: по мобильной сети — фото и голосовые; по Wi‑Fi — всё.
        assertTrue(policy.allows(AttachmentKind.IMAGE, unmetered = false))
        assertTrue(policy.allows(AttachmentKind.VOICE, unmetered = false))
        assertFalse(policy.allows(AttachmentKind.VIDEO, unmetered = false))
        assertFalse(policy.allows(AttachmentKind.FILE, unmetered = false))
        assertTrue(policy.allows(AttachmentKind.VIDEO, unmetered = true))
        assertTrue(policy.allows(AttachmentKind.FILE, unmetered = true))
    }

    /** «Никогда» запрещает и по Wi‑Fi, голосовые остаются всегда. */
    @Test
    fun neverBlocksEverythingButVoice() {
        // Дано: все правила «никогда».
        val policy = AutoDownloadPolicy(AutoDownloadRule.NEVER, AutoDownloadRule.NEVER, AutoDownloadRule.NEVER)

        // Тогда: ничего, кроме голосовых.
        assertFalse(policy.allows(AttachmentKind.IMAGE, unmetered = true))
        assertFalse(policy.allows(AttachmentKind.VIDEO, unmetered = true))
        assertFalse(policy.allows(AttachmentKind.FILE, unmetered = true))
        assertTrue(policy.allows(AttachmentKind.VOICE, unmetered = false))
    }

    /** «Всегда» разрешает по любой сети. */
    @Test
    fun alwaysAllowsOnMobileData() {
        // Дано: видео «всегда».
        val policy = AutoDownloadPolicy(videos = AutoDownloadRule.ALWAYS)

        // Тогда: по мобильной сети видео скачивается.
        assertTrue(policy.allows(AttachmentKind.VIDEO, unmetered = false))
    }

    /** Незнакомое значение правила в хранилище заменяется значением по умолчанию. */
    @Test
    fun unknownWireFallsBack() {
        assertEquals(AutoDownloadRule.WIFI, AutoDownloadRule.fromWire("слишком новое", AutoDownloadRule.WIFI))
        assertEquals(AutoDownloadRule.NEVER, AutoDownloadRule.fromWire("never", AutoDownloadRule.WIFI))
        assertEquals(AutoDownloadRule.ALWAYS, AutoDownloadRule.fromWire(null, AutoDownloadRule.ALWAYS))
    }
}
