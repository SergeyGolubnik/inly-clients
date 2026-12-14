/*
 * ChannelCipher.kt
 * Inly Android · Services · Каналы
 *
 * Что делает: шифр поста канала (protocol/channels.md § «Посты и комментарии»): AES-256-GCM ключом эпохи, AAD —
 * UTF-8 `inly-ch1|<group_id>|<ep>|<client_id>`, тело — base64(nonce 12 ‖ шифротекст ‖ тег 16).
 * Зачем: пост шифруется один раз для всех подписчиков (ADR-080); AAD не даёт переставить тело в другой канал,
 * эпоху или пост.
 * Связи: ChannelService (отправка, правка, показ), ChannelKeyStore (ключи эпох). Формат общий с iOS.
 */

package chat.inly.messenger.services.channels

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** AES-256-GCM поста канала. */
internal object ChannelCipher {
    /** Длина ключа эпохи, байт. */
    const val KEY_BYTES = 32

    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private const val TAG_BYTES = TAG_BITS / 8
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private val RNG = SecureRandom()

    /** Новый ключ эпохи: 32 случайных байта. */
    fun newKey(): ByteArray = ByteArray(KEY_BYTES).also(RNG::nextBytes)

    /** AAD поста: `inly-ch1|<group_id>|<ep>|<client_id>`. */
    fun aad(groupId: String, ep: Int, clientId: String): ByteArray =
        "$PREFIX|$groupId|$ep|$clientId".toByteArray(Charsets.UTF_8)

    /** Шифрует [plain] ключом [key]; итог — base64(nonce ‖ шифротекст ‖ тег). */
    fun seal(
        key: ByteArray,
        groupId: String,
        ep: Int,
        clientId: String,
        plain: ByteArray,
        nonce: ByteArray = ByteArray(NONCE_BYTES).also(RNG::nextBytes),
    ): String {
        require(key.size == KEY_BYTES && nonce.size == NONCE_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(aad(groupId, ep, clientId))
        return Base64.getEncoder().encodeToString(nonce + cipher.doFinal(plain))
    }

    /** Расшифровывает [body]; не тот ключ, чужой AAD, испорченное — `null`. */
    fun open(key: ByteArray, groupId: String, ep: Int, clientId: String, body: String): ByteArray? {
        if (key.size != KEY_BYTES) return null
        val bytes = runCatching { Base64.getDecoder().decode(body) }.getOrNull() ?: return null
        if (bytes.size < NONCE_BYTES + TAG_BYTES) return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(TAG_BITS, bytes, 0, NONCE_BYTES)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), spec)
            cipher.updateAAD(aad(groupId, ep, clientId))
            cipher.doFinal(bytes, NONCE_BYTES, bytes.size - NONCE_BYTES)
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    private const val PREFIX = "inly-ch1"
}
