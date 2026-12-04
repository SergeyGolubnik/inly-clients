/*
 * BackupFileTest.kt
 * Inly Android · Services · Копия переписки · тесты
 *
 * Что проверяет: копия `.inlybak` (protocol/history-transfer.md § Б): векторы ключа фразы, запись и чтение,
 * неверная фраза, обрезка и перестановка частей, смена фразы без перешифровки тела, ключи на телефоне.
 * Связи: BackupFile, BackupCrypto, BackupKeyStore, RecoveryPhrase.backupKey.
 */

package chat.inly.messenger.services.backup

import chat.inly.messenger.services.recovery.RecoveryPhrase
import chat.inly.messenger.services.testing.InMemorySecureStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import kotlin.random.Random

/** Копия переписки. */
class BackupFileTest {
    /** Ключ фразы для копии — как в протоколе. */
    @Test
    fun phraseKeyVectors() {
        assertEquals("sjwWKk7X2vW2lmZ_DD6g7h0PCiL5s2tBc4424IbqIJU", b64(RecoveryPhrase.backupKey(ByteArray(16))))
        val sevens = ByteArray(16) { 0x7f }
        assertEquals("xqEZlzMrQ-8iBIX1v0LqMJbaMcUS-pkCGdwOl2bi80Q", b64(RecoveryPhrase.backupKey(sevens)))
        assertEquals("caNTFgXBbeJdDpfWFYZdqN1ewx8oq0zJI6NfNvEdrd0", b64(RecoveryPhrase.backupKey(ByteArray(16) { -1 })))
    }

    /** Три части туда и обратно; другая фраза — WrongKey. */
    @Test
    fun roundTripAndWrongKey() {
        val keys = BackupKeyStore(InMemorySecureStore())
        keys.wrapWithPhrase(PHRASE_KEY)
        val plain = Random(1).nextBytes(BackupFile.CHUNK * 2 + 100)
        val file = write(keys, plain)
        val out = ByteArrayOutputStream()
        val opened = BackupFile.read(ByteArrayInputStream(file), out) { keys.unwrap(PHRASE_KEY, it) }
        assertTrue(opened is BackupReadResult.Opened)
        assertEquals(3, (opened as BackupReadResult.Opened).header.parts)
        assertArrayEquals(plain, out.toByteArray())
        assertArrayEquals(keys.mbk(), opened.mbk)
        assertEquals(BackupReadResult.WrongKey, read(file, ByteArray(32), keys))
        assertEquals(BackupReadResult.NotBackup, read("hello".toByteArray(), PHRASE_KEY, keys))
    }

    /** Обрезанный файл и переставленные части — Corrupt, а не молча неполная копия. */
    @Test
    fun truncatedOrReorderedIsCorrupt() {
        val keys = BackupKeyStore(InMemorySecureStore()).also { it.wrapWithPhrase(PHRASE_KEY) }
        val plain = Random(2).nextBytes(BackupFile.CHUNK * 2 + 100)
        val file = write(keys, plain)
        val read = { bytes: ByteArray -> read(bytes, PHRASE_KEY, keys) }
        // Отрезана последняя часть целиком: вторая часть встаёт последней — тег не сходится.
        val full = BackupFile.CHUNK + BackupCrypto.IV_BYTES + BackupCrypto.TAG_BYTES
        val lastLength = 100 + BackupCrypto.IV_BYTES + BackupCrypto.TAG_BYTES
        assertEquals(BackupReadResult.Corrupt, read(file.copyOf(file.size - lastLength)))
        assertEquals(BackupReadResult.Corrupt, read(file.copyOf(file.size - 5)))
        // Первые две части поменяли местами.
        val body = file.size - 2 * full - lastLength
        val swapped = file.copyOf()
        System.arraycopy(file, body + full, swapped, body, full)
        System.arraycopy(file, body, swapped, body + full, full)
        assertEquals(BackupReadResult.Corrupt, read(swapped))
    }

    /** Новая фраза: заголовок с новой обёрткой открывается новой и не открывается старой; тело то же. */
    @Test
    fun rewrapForNewPhrase() {
        val keys = BackupKeyStore(InMemorySecureStore()).also { it.wrapWithPhrase(PHRASE_KEY) }
        val plain = Random(3).nextBytes(1000)
        val file = write(keys, plain)
        val newKey = ByteArray(32) { 9 }
        keys.wrapWithPhrase(newKey)
        val rewrapped = ByteArrayOutputStream()
            .also { BackupFile.rewrap(ByteArrayInputStream(file), it, keys.wraps()) }
            .toByteArray()
        val out = ByteArrayOutputStream()
        val opened = BackupFile.read(ByteArrayInputStream(rewrapped), out) { keys.unwrap(newKey, it) }
        assertTrue(opened is BackupReadResult.Opened)
        assertArrayEquals(plain, out.toByteArray())
        assertEquals(BackupReadResult.WrongKey, read(rewrapped, PHRASE_KEY, keys))
    }

    /** Ключи телефона: MBK один и тот же, без фразы обёрток нет, ключ восстановления отдаётся один раз. */
    @Test
    fun keyStore() {
        val store = InMemorySecureStore()
        val keys = BackupKeyStore(store)
        assertEquals(emptyList<BackupWrap>(), keys.wraps())
        val mbk = keys.mbk()
        assertArrayEquals(mbk, BackupKeyStore(store).mbk())
        keys.wrapWithPhrase(PHRASE_KEY)
        assertEquals(1, keys.wraps().size)
        keys.dropPhraseWrap()
        assertEquals(emptyList<BackupWrap>(), keys.wraps())
        keys.rememberRecovered(PHRASE_KEY)
        assertArrayEquals(PHRASE_KEY, keys.takeRecoveredPhraseKey())
        assertNull(keys.takeRecoveredPhraseKey())
    }

    private fun write(keys: BackupKeyStore, plain: ByteArray): ByteArray = ByteArrayOutputStream().also {
        val meta = BackupMeta(DEVICE, CREATED_AT, keys.wraps())
        BackupFile.write(it, ByteArrayInputStream(plain), plain.size.toLong(), keys.mbk(), meta)
    }.toByteArray()

    /** Прочитать копию [bytes] ключом фразы [phraseKey]; открытый текст не нужен. */
    private fun read(bytes: ByteArray, phraseKey: ByteArray, keys: BackupKeyStore): BackupReadResult =
        BackupFile.read(ByteArrayInputStream(bytes), ByteArrayOutputStream()) { keys.unwrap(phraseKey, it) }

    private fun b64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private companion object {
        const val DEVICE = "11111111-2222-3333-4444-555555555555"
        const val CREATED_AT = 1_700_000_000L
        val PHRASE_KEY = ByteArray(32) { 1 }
    }
}
