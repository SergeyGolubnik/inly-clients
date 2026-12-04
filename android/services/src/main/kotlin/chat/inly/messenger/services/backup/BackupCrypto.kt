/*
 * BackupCrypto.kt
 * Inly Android · Services · Копия переписки
 *
 * Что делает: шифр копии переписки `.inlybak` (C-0065, ADR-070, protocol/history-transfer.md § Б): обёртка ключа копии
 * MBK ключом фразы, ключа данных DK ключом MBK, части AES-256-GCM с AAD (номер части + признак последней).
 * Зачем: копия лежит в облаке пользователя — Apple, Google и сервер Inly её не читают; обрезку и перестановку частей
 * видно.
 * Связи: BackupFile (формат файла), RecoveryPhrase.backupKey (ключ фразы); тест — BackupFileTest.
 * Аналог на iOS — BackupCrypto.swift.
 */

package chat.inly.messenger.services.backup

import kotlinx.serialization.Serializable
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Обёрнутый ключ: AES-256-GCM, base64url без `=`.
 *
 * @property iv 12 байт.
 * @property ct шифротекст с тегом.
 */
@Serializable
public data class WrappedKey(val iv: String, val ct: String)

/** Шифр копии переписки. */
internal object BackupCrypto {
    /** Длина ключей, байт. */
    const val KEY_BYTES = 32

    /** iv части, байт. */
    const val IV_BYTES = 12

    /** Тег GCM, байт. */
    const val TAG_BYTES = 16

    private const val TAG_BITS = 128
    private const val MBK_AAD = "inly-backup-v1 mbk"
    private val random = SecureRandom()
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    /** Новый случайный ключ (MBK или DK). */
    fun newKey(): ByteArray = ByteArray(KEY_BYTES).also(random::nextBytes)

    /** MBK под ключом фразы. */
    fun wrapMbk(phraseKey: ByteArray, mbk: ByteArray): WrappedKey = wrap(phraseKey, mbk, MBK_AAD.toByteArray())

    /** MBK из обёртки; не тот ключ фразы — `null`. */
    fun unwrapMbk(phraseKey: ByteArray, wrapped: WrappedKey): ByteArray? =
        unwrap(phraseKey, wrapped, MBK_AAD.toByteArray())

    /** DK под MBK, привязан к устройству и времени копии. */
    fun wrapDataKey(mbk: ByteArray, dk: ByteArray, deviceId: String, createdAt: Long): WrappedKey =
        wrap(mbk, dk, dataKeyAad(deviceId, createdAt))

    /** DK из обёртки; `null` — не тот MBK или заголовок подменён. */
    fun unwrapDataKey(mbk: ByteArray, wrapped: WrappedKey, deviceId: String, createdAt: Long): ByteArray? =
        unwrap(mbk, wrapped, dataKeyAad(deviceId, createdAt))

    /** Часть [index]: iv ‖ AES-256-GCM(key, chunk, aad = u32 BE index ‖ u8 last) ‖ тег. */
    fun sealPart(key: ByteArray, index: Int, last: Boolean, chunk: ByteArray): ByteArray {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = cipher(Cipher.ENCRYPT_MODE, key, iv)
        cipher.updateAAD(partAad(index, last))
        return iv + cipher.doFinal(chunk)
    }

    /** Открыть часть; не тот ключ, номер или признак последней — `null`. */
    fun openPart(key: ByteArray, index: Int, last: Boolean, part: ByteArray): ByteArray? = runCatching {
        val cipher = cipher(Cipher.DECRYPT_MODE, key, part.copyOfRange(0, IV_BYTES))
        cipher.updateAAD(partAad(index, last))
        cipher.doFinal(part, IV_BYTES, part.size - IV_BYTES)
    }.getOrNull()

    private fun wrap(key: ByteArray, plain: ByteArray, aad: ByteArray): WrappedKey {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = cipher(Cipher.ENCRYPT_MODE, key, iv)
        cipher.updateAAD(aad)
        return WrappedKey(encoder.encodeToString(iv), encoder.encodeToString(cipher.doFinal(plain)))
    }

    private fun unwrap(key: ByteArray, wrapped: WrappedKey, aad: ByteArray): ByteArray? = runCatching {
        val cipher = cipher(Cipher.DECRYPT_MODE, key, decoder.decode(wrapped.iv))
        cipher.updateAAD(aad)
        cipher.doFinal(decoder.decode(wrapped.ct))
    }.getOrNull()

    private fun cipher(mode: Int, key: ByteArray, iv: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        }

    private fun dataKeyAad(deviceId: String, createdAt: Long): ByteArray =
        "inly-backup-v1 dk\n$deviceId\n$createdAt".toByteArray()

    private fun partAad(index: Int, last: Boolean): ByteArray =
        ByteBuffer.allocate(Int.SIZE_BYTES + 1).putInt(index).put(if (last) 1 else 0).array()
}
