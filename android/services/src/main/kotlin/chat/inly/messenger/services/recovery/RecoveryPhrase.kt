/*
 * RecoveryPhrase.kt
 * Inly Android · Services · Резервная фраза
 *
 * Что делает: фраза BIP39 из 12 слов (C-0050, ADR-069, protocol/recovery.md): создание, проверка ввода (слово из
 * словаря, контрольная сумма), подсказки слов и вывод recovery_id / recovery_auth / verifier через HKDF-SHA256.
 * Зачем: фраза и ключи одинаковы на Android, десктопе и iOS — проверяют тестовые векторы recovery.md.
 * Связи: словарь — Bip39Words; ключами пользуется RecoveryService. Аналог на iOS — RecoveryPhrase.swift.
 */

package chat.inly.messenger.services.recovery

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Фраза BIP39. */
public object RecoveryPhrase {
    /** Слов во фразе. */
    public const val WORD_COUNT: Int = 12

    /** Новая фраза из 128 случайных бит. */
    public fun generate(random: SecureRandom = SecureRandom()): List<String> =
        words(ByteArray(ENTROPY_BYTES).also(random::nextBytes))

    /** Проверка ввода: слова в любом регистре, разделитель — любые пробелы. */
    public fun check(input: String): PhraseCheck =
        check(input.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() })

    /** Проверка списка слов. */
    public fun check(input: List<String>): PhraseCheck {
        // Слова без пробелов, в нижнем регистре.
        val list = input.map { it.trim().lowercase() }
        if (list.size != WORD_COUNT) return PhraseCheck.WrongCount(list.size)
        // Номера слов в словаре.
        val indexes = list.mapIndexed { i, word ->
            index[word] ?: return PhraseCheck.UnknownWord(i)
        }
        // 132 бита: 128 энтропии и 4 контрольной суммы.
        var bits = java.math.BigInteger.ZERO
        for (n in indexes) bits = bits.shiftLeft(WORD_BITS).or(java.math.BigInteger.valueOf(n.toLong()))
        // Последние 4 бита — сумма.
        val checksum = bits.toInt() and CHECKSUM_MASK
        // Энтропия числом.
        val raw = bits.shiftRight(CHECKSUM_BITS).toByteArray()
        // BigInteger отдаёт лишний нулевой байт знака или меньше байт для малых чисел — выравниваем до 16.
        val entropy = ByteArray(ENTROPY_BYTES)
        // Младшие 16 байт числа.
        val tail = raw.takeLast(ENTROPY_BYTES).toByteArray()
        tail.copyInto(entropy, ENTROPY_BYTES - tail.size)
        return if (checksumOf(entropy) == checksum) PhraseCheck.Valid(entropy) else PhraseCheck.BadChecksum
    }

    /** Слова словаря, начинающиеся с [prefix] (для подсказки при вводе), не больше [limit]. */
    public fun suggestions(prefix: String, limit: Int = SUGGESTIONS): List<String> {
        // Начало слова без пробелов.
        val p = prefix.trim().lowercase()
        if (p.isEmpty()) return emptyList()
        return Bip39Words.all.asSequence().filter { it.startsWith(p) }.take(limit).toList()
    }

    /** Есть ли слово в словаре. */
    public fun isWord(word: String): Boolean = index.containsKey(word.trim().lowercase())

    /** Ключи для сервера из энтропии (protocol/recovery.md § «Фраза и ключи»). */
    internal fun keys(entropy: ByteArray): RecoveryKeys {
        // Поиск фразы.
        val id = hkdf(entropy, "id", ID_BYTES)
        // Секрет восстановления.
        val auth = hkdf(entropy, "auth", AUTH_BYTES)
        // Хэш секрета для сервера.
        val verifier = MessageDigest.getInstance("SHA-256").digest(auth)
        return RecoveryKeys(b64(id), b64(auth), b64(verifier))
    }

    /** Ключ фразы для копии переписки: HKDF(E, info "backup", 32) (C-0065, protocol/history-transfer.md § «Ключи»). */
    internal fun backupKey(entropy: ByteArray): ByteArray = hkdf(entropy, "backup", AUTH_BYTES)

    /** Слова из энтропии: 128 бит + 4 бита SHA-256 → 12 номеров по 11 бит. */
    internal fun words(entropy: ByteArray): List<String> {
        // 132 бита: энтропия и сумма.
        val bits = java.math.BigInteger(1, entropy).shiftLeft(CHECKSUM_BITS)
            .or(java.math.BigInteger.valueOf(checksumOf(entropy).toLong()))
        return (WORD_COUNT - 1 downTo 0).map { i ->
            Bip39Words.all[bits.shiftRight(i * WORD_BITS).toInt() and WORD_MASK]
        }
    }

    /** Первые 4 бита SHA-256 энтропии. */
    private fun checksumOf(entropy: ByteArray): Int =
        (MessageDigest.getInstance("SHA-256").digest(entropy)[0].toInt() and BYTE_MASK) shr (BYTE_BITS - CHECKSUM_BITS)

    /** HKDF-SHA256 (RFC 5869), соль `inly-recovery-v1`. */
    private fun hkdf(ikm: ByteArray, info: String, length: Int): ByteArray {
        // Извлечённый ключ HKDF.
        val prk = hmac(SALT.toByteArray(), ikm)
        // Накопленный выход.
        val out = java.io.ByteArrayOutputStream()
        // Предыдущий блок T(i-1).
        var block = ByteArray(0)
        // Номер блока.
        var counter = 1
        while (out.size() < length) {
            block = hmac(prk, block + info.toByteArray() + byteArrayOf(counter.toByte()))
            out.write(block)
            counter += 1
        }
        return out.toByteArray().copyOf(length)
    }

    /** HMAC-SHA256 [data] ключом [key]. */
    private fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance(HMAC).run {
            init(SecretKeySpec(key, HMAC))
            doFinal(data)
        }

    /** base64url без `=`. */
    private fun b64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    /** Слово → номер. */
    private val index: Map<String, Int> by lazy { Bip39Words.all.withIndex().associate { (i, w) -> w to i } }

    /** Байт энтропии. */
    private const val ENTROPY_BYTES = 16

    /** Байт recovery_id. */
    private const val ID_BYTES = 16

    /** Байт recovery_auth. */
    private const val AUTH_BYTES = 32

    /** Бит на слово. */
    private const val WORD_BITS = 11

    /** Маска номера слова. */
    private const val WORD_MASK = 0x7FF

    /** Бит контрольной суммы. */
    private const val CHECKSUM_BITS = 4

    /** Маска контрольной суммы. */
    private const val CHECKSUM_MASK = 0xF

    /** Маска байта. */
    private const val BYTE_MASK = 0xFF

    /** Бит в байте. */
    private const val BYTE_BITS = 8

    /** Подсказок по умолчанию. */
    private const val SUGGESTIONS = 4

    /** Соль HKDF (protocol/recovery.md). */
    private const val SALT = "inly-recovery-v1"

    /** Алгоритм HMAC. */
    private const val HMAC = "HmacSHA256"
}
