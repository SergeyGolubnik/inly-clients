/*
 * PinHasher.kt
 * Inly Android · Services · Блокировка
 *
 * Что делает: считает PBKDF2-SHA256 кода-пароля с солью и сравнивает за постоянное время.
 * Зачем: сам код на телефоне не хранится (ADR-066); перебор 10 000 вариантов по украденному файлу дорог.
 * Связи: LocalAppLock. Параметры совпадают с iOS (PinHasher.swift).
 */

package chat.inly.messenger.services.lock

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Хеш кода-пароля.
 *
 * @property random источник соли.
 */
internal class PinHasher(private val random: SecureRandom = SecureRandom()) {
    /** Новая случайная соль. */
    fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also(random::nextBytes)

    /** PBKDF2-SHA256 кода [pin] с солью [salt] за [iterations] итераций. */
    fun hash(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        // Параметры вывода ключа; пароль стирается после расчёта.
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Совпадает ли код [pin] с хешем [expected]; сравнение за постоянное время. */
    fun matches(pin: String, salt: ByteArray, iterations: Int, expected: ByteArray): Boolean =
        MessageDigest.isEqual(hash(pin, salt, iterations), expected)

    /** Параметры хеша. */
    companion object {
        /** Алгоритм. */
        private const val ALGORITHM = "PBKDF2WithHmacSHA256"

        /** Длина соли, байт. */
        private const val SALT_BYTES = 16

        /** Длина хеша, бит. */
        private const val KEY_BITS = 256

        /** Итераций для нового кода. */
        const val ITERATIONS: Int = 120_000
    }
}
