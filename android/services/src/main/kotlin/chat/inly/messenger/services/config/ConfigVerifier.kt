/*
 * ConfigVerifier.kt
 * Inly Android · Services · Конфиг сервера
 *
 * Что делает: проверяет ответ `GET /v1/config`: подпись ECDSA P-256 / SHA-256 байтов payload зашитым ключом по
 * `key_id`, срок годности, непустой список https-адресов. Возвращает payload или `null`.
 * Зачем: неподписанный, подделанный или просроченный конфиг игнорируется (C-0010) — адреса не подменить.
 * Связи: ConfigKeys, ConfigDto, ServerDirectory; сервер — `server/lib/client-config.mjs`;
 * iOS — ClientConfig.swift.
 */

package chat.inly.messenger.services.config

import chat.inly.messenger.services.backend.dto.BackendJson
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Проверка подписанного конфига.
 *
 * @property keys открытые ключи по `key_id` (base64 DER SPKI).
 */
internal class ConfigVerifier(private val keys: Map<String, String> = ConfigKeys.pinned) {
    /** Разбирает текст ответа и проверяет его; `null` — конфиг не принят. */
    fun verify(body: String, nowSeconds: Long): ConfigPayload? {
        // Конверт ответа.
        val signed = try {
            BackendJson.format.decodeFromString(SignedConfig.serializer(), body)
        } catch (_: IllegalArgumentException) {
            return null
        }
        return verify(signed, nowSeconds)
    }

    /** Проверяет конверт: ключ, подпись, срок, адреса. */
    fun verify(signed: SignedConfig, nowSeconds: Long): ConfigPayload? {
        // Открытый ключ слота `key_id`.
        val key = keys[signed.keyId] ?: return null
        // Байты payload и подписи.
        val bytes = decode(signed.payload) ?: return null
        val signature = decode(signed.signature) ?: return null
        if (!signatureValid(key, bytes, signature)) return null
        // Payload.
        val payload = try {
            BackendJson.format.decodeFromString(ConfigPayload.serializer(), bytes.decodeToString())
        } catch (_: IllegalArgumentException) {
            return null
        }
        val usable = payload.expiresAt > nowSeconds && payload.servers.isNotEmpty() &&
            payload.servers.all { it.url.startsWith(HTTPS) }
        return payload.takeIf { usable }
    }

    /** base64url без `=` (и с ним); кривое — `null`. */
    private fun decode(value: String): ByteArray? =
        try {
            Base64.getUrlDecoder().decode(value)
        } catch (_: IllegalArgumentException) {
            null
        }

    /** Подпись DER ECDSA P-256 / SHA-256 сходится с ключом. */
    private fun signatureValid(keyBase64: String, data: ByteArray, signature: ByteArray): Boolean =
        try {
            // Открытый ключ из SPKI.
            val spec = X509EncodedKeySpec(Base64.getDecoder().decode(keyBase64))
            // Ключ для проверки.
            val publicKey = KeyFactory.getInstance(EC).generatePublic(spec)
            Signature.getInstance(ALGORITHM).run {
                initVerify(publicKey)
                update(data)
                verify(signature)
            }
        } catch (_: GeneralSecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }

    /** Имена алгоритмов. */
    private companion object {
        /** Ключи эллиптических кривых. */
        const val EC = "EC"

        /** Подпись. */
        const val ALGORITHM = "SHA256withECDSA"

        /** Только https-адреса серверов. */
        const val HTTPS = "https://"
    }
}
