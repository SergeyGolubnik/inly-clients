/*
 * ServerDirectoryTest.kt
 * Inly Android · Services · Тесты · Конфиг сервера
 *
 * Что делает: проверяет подписанный конфиг (C-0010): подпись зашитым ключом, отказ неподписанного, подделанного,
 * просроченного и чужого ключа; кэш, перебор адресов по `priority`, переключение при сетевом сбое, отказ от старого.
 * Зачем: от этого зависит, куда приложение шлёт всё; подменённый адрес не должен пройти.
 * Связи: ConfigVerifier, ServerDirectory; формат — `protocol/fixtures/config.payload.json`.
 */

package chat.inly.messenger.services.config

import chat.inly.messenger.core.util.WallClock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** Тесты конфига сервера. */
class ServerDirectoryTest {
    /** Ключ подписи «сервера» теста. */
    private val pair: KeyPair = newKeyPair()

    /** Проверка с ключом теста под именем `cfg-test`. */
    private val verifier = ConfigVerifier(mapOf(KEY_ID to Base64.getEncoder().encodeToString(pair.public.encoded)))

    /** Часы теста. */
    private val clock = WallClock { NOW }

    /** Подписанный ответ с адресами [urls] (priority по порядку), сроком [expiresAt] и временем [issuedAt]. */
    private fun signed(
        urls: List<String> = listOf(DIRECT, EU),
        issuedAt: Long = NOW,
        expiresAt: Long = NOW + DAY,
        keyId: String = KEY_ID,
        key: KeyPair = pair,
    ): String {
        // Список серверов JSON.
        val servers = urls
            .mapIndexed { i, u -> """{"url":"$u","region":"r$i","priority":${i + 1}}""" }
            .joinToString(",")
        // Байты payload.
        val payload = (
            """{"version":1,"issued_at":$issuedAt,"expires_at":$expiresAt,"min_proto":1,"servers":[$servers],""" +
                """"turn":[],"features":{"messages":true,"calls":true,"video":false,""" +
                """"callkit":false,"attachments":true},"limits":{"message_max_chars":2000,""" +
                """"attachment_max_bytes":26214400,"call_max_minutes":240},"extra":1}"""
            ).toByteArray()
        // Подпись DER.
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(key.private)
            update(payload)
            sign()
        }
        // Кодировщик base64url без `=`.
        val b64 = Base64.getUrlEncoder().withoutPadding()
        return """{"payload":"${b64.encodeToString(payload)}",""" +
            """"signature":"${b64.encodeToString(signature)}","key_id":"$keyId"}"""
    }

    /** Подписанный зашитым ключом конфиг принимается; неизвестные поля не мешают. */
    @Test
    fun validConfigIsAccepted() {
        // Принятый конфиг.
        val payload = verifier.verify(signed(), NOW)
        assertNotNull(payload)
        payload!!
        assertEquals(listOf(DIRECT, EU), payload.orderedUrls)
        assertTrue(payload.features.messages)
        assertEquals(240, payload.limits.callMaxMinutes)
    }

    /** Подделка, просрочка, чужой ключ, неизвестный key_id и мусор — отказ. */
    @Test
    fun forgedExpiredAndUnknownAreRejected() {
        // Подпись от другого ключа под тем же key_id.
        val other = newKeyPair()
        assertNull(verifier.verify(signed(key = other), NOW))
        assertNull(verifier.verify(signed(expiresAt = NOW - 1), NOW))
        assertNull(verifier.verify(signed(keyId = "cfg-nope"), NOW))
        assertNull(verifier.verify(signed(urls = listOf("http://evil.example")), NOW))
        assertNull(verifier.verify("""{"payload":"e30","signature":"","key_id":"$KEY_ID"}""", NOW))
        assertNull(verifier.verify("не json", NOW))
        // Подменённый payload при старой подписи.
        val good = signed()
        // Чужой payload base64url.
        val forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
            """{"version":1,"issued_at":1,"expires_at":9999999999,""".plus(
                """"servers":[{"url":"https://evil.example"}]}""",
            ).toByteArray(),
        )
        // Ответ с подменённым payload.
        val forged = good.replace(Regex("\"payload\":\"[^\"]+\""), "\"payload\":\"$forgedPayload\"")
        assertNull(verifier.verify(forged, NOW))
    }

    /** Зашитый ключ cfg-2026-1 — валидный P-256 SPKI (иначе на проде ни один конфиг не пройдёт). */
    @Test
    fun pinnedKeyParses() {
        // Байты зашитого ключа.
        val spki = Base64.getDecoder().decode(ConfigKeys.pinned.getValue("cfg-2026-1"))
        // Разобранный ключ.
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(spki))
        assertEquals("EC", key.algorithm)
    }

    /** Без кэша и сети — адрес по умолчанию; первый ответивший по порядку становится текущим и уходит в кэш. */
    @Test
    fun refreshWalksServersInPriorityOrder() = runTest {
        // Кэш и «сеть»: прямой недоступен, eu отвечает.
        val cache = MemoryCache(signed())
        val asked = mutableListOf<String>()
        // Каталог: прямой не отвечает, eu отдаёт свежий конфиг.
        val directory = ServerDirectory(
            cache = cache,
            fetch = { url ->
                asked += url
                if (url == DIRECT) null else signed(issuedAt = NOW + 1)
            },
            clock = clock,
            verifier = verifier,
            defaultUrl = DIRECT,
        )
        directory.load()
        assertEquals(DIRECT, directory.activeUrl.value)

        assertTrue(directory.refresh())

        assertEquals(listOf(DIRECT, EU), asked)
        assertEquals(EU, directory.activeUrl.value)
        assertEquals(NOW + 1, verifier.verify(cache.body!!, NOW)!!.issuedAt)
    }

    /** Сетевой сбой на текущем адресе переключает на следующий по кругу; сбой на старом адресе — нет. */
    @Test
    fun networkFailureSwitchesToNextServer() = runTest {
        // Каталог без сети с кэшем двух адресов.
        val directory = ServerDirectory(MemoryCache(signed()), { null }, clock, verifier, DIRECT)
        directory.load()

        directory.reportNetworkFailure("$DIRECT/v1/contacts")
        assertEquals(EU, directory.activeUrl.value)
        directory.reportNetworkFailure("$DIRECT/v1/contacts")
        assertEquals(EU, directory.activeUrl.value)
        directory.reportNetworkFailure("$EU/v1/messages")
        assertEquals(DIRECT, directory.activeUrl.value)
    }

    /** Просроченный кэш игнорируется, конфиг старше принятого не заменяет его, никто не ответил — всё прежнее. */
    @Test
    fun staleAndOlderConfigsAreIgnored() = runTest {
        // Каталог с просроченным кэшем.
        val expiredCache = MemoryCache(signed(listOf(EU), expiresAt = NOW - 1))
        // Каталог над ним.
        val expired = ServerDirectory(expiredCache, { null }, clock, verifier, DIRECT)
        expired.load()
        assertEquals(DIRECT, expired.activeUrl.value)
        assertFalse(expired.refresh())

        // Кэш свежее, чем ответ сервера.
        val cache = MemoryCache(signed(issuedAt = NOW))
        // Каталог, которому сервер отдаёт старый конфиг.
        val directory = ServerDirectory(cache, { signed(listOf(EU), issuedAt = NOW - 10) }, clock, verifier, DIRECT)
        directory.load()
        assertFalse(directory.refresh())
        assertEquals(DIRECT, directory.activeUrl.value)
        assertEquals(listOf(DIRECT, EU), directory.current!!.orderedUrls)
    }

    /**
     * Кэш в памяти.
     *
     * @property body сохранённый текст.
     */
    private class MemoryCache(var body: String?) : ConfigCache {
        /** Сохранённое. */
        override suspend fun read(): String? = body

        /** Сохраняет. */
        override suspend fun write(body: String) {
            this.body = body
        }
    }

    /** Значения теста. */
    private companion object {
        /** Имя ключа теста. */
        const val KEY_ID = "cfg-test"

        /** Новая пара ключей P-256. */
        fun newKeyPair(): KeyPair =
            KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

        /** «Сейчас». */
        const val NOW = 1_800_000_000L

        /** Сутки. */
        const val DAY = 86_400L

        /** Прямой адрес. */
        const val DIRECT = "https://inly.chat"

        /** Адрес через Cloudflare. */
        const val EU = "https://eu.inly.chat"
    }
}
