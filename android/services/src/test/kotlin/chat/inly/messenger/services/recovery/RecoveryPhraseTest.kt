/*
 * RecoveryPhraseTest.kt
 * Inly Android · Services · Резервная фраза · тесты
 *
 * Что делает: проверяет — словарь совпадает с protocol/bip39-english.txt; тестовые векторы protocol/recovery.md;
 * ошибки ввода;
 * новая фраза проходит проверку; подсказки слов.
 * Зачем: фраза и ключи обязаны совпадать с iOS и сервером (ADR-069).
 * Связи: RecoveryPhrase, Bip39Words, protocol/recovery.md.
 */

package chat.inly.messenger.services.recovery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

/** Фраза BIP39 и ключи. */
class RecoveryPhraseTest {
    /** Словарь — байт в байт файл протокола (SHA-256 bitcoin/bips english.txt). */
    @Test
    fun wordlistMatchesProtocol() {
        val text = Bip39Words.all.joinToString("") { "$it\n" }
        // SHA-256 словаря в hex.
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }
        assertEquals(2048, Bip39Words.all.size)
        assertEquals("2f5eed53a4727b4bf8880d8f3f199efc90e58503646d9ff8eff3a2ed3b24dbda", hash)
    }

    /** Векторы recovery.md: фраза → энтропия → recovery_id / recovery_auth / verifier. */
    @Test
    fun vectors() {
        for ((phrase, expected) in VECTORS) {
            val valid = RecoveryPhrase.check(phrase) as PhraseCheck.Valid
            val keys = RecoveryPhrase.keys(valid.entropy)
            assertEquals(expected, listOf(keys.recoveryId, keys.recoveryAuth, keys.verifier))
            assertEquals(phrase.split(" "), RecoveryPhrase.words(valid.entropy))
        }
    }

    /** Ошибки ввода: число слов, слово не из словаря, контрольная сумма; регистр и пробелы не мешают. */
    @Test
    fun inputErrors() {
        assertEquals(PhraseCheck.WrongCount(11), RecoveryPhrase.check(List(11) { "abandon" }))
        // Четвёртое слово с опечаткой.
        val typo = "zoo zoo zoo zooo zoo zoo zoo zoo zoo zoo zoo wrong"
        assertEquals(PhraseCheck.UnknownWord(3), RecoveryPhrase.check(typo))
        assertEquals(PhraseCheck.BadChecksum, RecoveryPhrase.check(List(12) { "abandon" }))
        assertTrue(RecoveryPhrase.check("  ZOO zoo\tzoo zoo zoo zoo zoo zoo zoo zoo zoo   Wrong ") is PhraseCheck.Valid)
    }

    /** Новая фраза — 12 слов, проходит проверку; подсказки по началу слова. */
    @Test
    fun generateAndSuggest() {
        repeat(50) {
            val words = RecoveryPhrase.generate()
            assertEquals(12, words.size)
            assertTrue(RecoveryPhrase.check(words) is PhraseCheck.Valid)
        }
        assertEquals(listOf("abandon", "ability", "able", "about"), RecoveryPhrase.suggestions("ab"))
        assertEquals(listOf("zoo"), RecoveryPhrase.suggestions("zoo"))
        assertTrue(RecoveryPhrase.suggestions("").isEmpty())
    }

    private companion object {
        val VECTORS = mapOf(
            "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about" to listOf(
                "BavT2acBTGFyiJJP4CJMGg",
                "bRicw7dL3FB4ZqlWE7V5wOKwKftsJ-DqxQqDopC8A4I",
                "u_cTouRmEt_6zIRm8FZI4dFlq1Dl47jGlIi9T1mwF0I",
            ),
            "legal winner thank year wave sausage worth useful legal winner thank yellow" to listOf(
                "xEZyr10sMf-v4AvQ21C1ug",
                "fBbC-VQOv9-kUOQtoHw1puna1oOUm_M93-8_68TnDp0",
                "xzpfzs9Bd0uOQIrxdnNJ_mJCY4aoZ6wCTZC44V69Qvc",
            ),
            "zoo zoo zoo zoo zoo zoo zoo zoo zoo zoo zoo wrong" to listOf(
                "4axYYOqeZ6JtsQX7hziGmg",
                "it0C-eRUMPeVkB9vc8D0iRpq3_3R52W9utJuW5HI5eA",
                "Blqw6J6EVO1CZDzjVz8RZEG_hc3yxR8wzIbCeY8sDFg",
            ),
        )
    }
}
