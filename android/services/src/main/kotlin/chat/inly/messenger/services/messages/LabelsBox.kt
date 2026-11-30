/*
 * LabelsBox.kt
 * Inly Android · Services · Устройства
 *
 * Что делает: пакет меток контактов телефона для привязанного устройства и его шифр (ECIES P-256: эфемерный ключ,
 * ECDH, HKDF-SHA256 `inly-labels-v1`, AES-256-GCM) — protocol/ws/device.json, LabelsBox (C-0040, ADR-055).
 * Зачем: метки живут только на телефоне; сервер пересылает шифротекст и прочитать его не может.
 * Связи: шлёт LinkedDevicesService (телефон), открывает десктоп ключом устройства; разбирает DeviceChannelParser.
 */

package chat.inly.messenger.services.messages

import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Шифротекст меток.
 *
 * @property epk эфемерный открытый ключ отправителя, SPKI DER base64url.
 * @property iv 12 байт GCM, base64url.
 * @property ct шифротекст с тегом, base64url.
 */
public data class LabelsBox(val epk: String, val iv: String, val ct: String)

/** Шифр пакета меток. */
public object LabelsCipher {
    /** Строка контекста HKDF. */
    private const val INFO = "inly-labels-v1"

    /** Длина тега GCM, бит. */
    private const val TAG_BITS = 128

    /** Длина iv, байт. */
    private const val IV_BYTES = 12

    /** Длина ключа AES, байт. */
    private const val KEY_BYTES = 32

    private val random = SecureRandom()
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    /** Шифрует [plain] открытым ключом устройства [recipientSpki] (SPKI DER base64url). */
    public fun seal(recipientSpki: String, plain: String): LabelsBox {
        val recipient = publicKey(recipientSpki)
        val eph = KeyPairGenerator.getInstance("EC").run {
            initialize(ECGenParameterSpec("secp256r1"))
            generateKeyPair()
        }
        val key = derive(eph.private, recipient)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return LabelsBox(
            encoder.encodeToString(eph.public.encoded),
            encoder.encodeToString(iv),
            encoder.encodeToString(ct)
        )
    }

    /** Открывает [box] закрытым ключом устройства; `null` — не тот ключ или пакет испорчен. */
    public fun open(privateKey: PrivateKey, box: LabelsBox): String? = runCatching {
        val key = derive(privateKey, publicKey(box.epk))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, decoder.decode(box.iv)))
        String(cipher.doFinal(decoder.decode(box.ct)), Charsets.UTF_8)
    }.getOrNull()

    /** Случайный ключ меток учётной записи (32 байта, base64url) — телефон создаёт один раз (C-0042). */
    public fun newKey(): String = encoder.encodeToString(ByteArray(KEY_BYTES).also(random::nextBytes))

    /** AES-256-GCM ключом [key] (base64url) → пара iv, ct (base64url) — метка с десктопа (C-0042). */
    public fun sealWith(key: String, plain: String): Pair<String, String> {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(decoder.decode(key), "AES"), GCMParameterSpec(TAG_BITS, iv))
        return encoder.encodeToString(iv) to encoder.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)))
    }

    /** Открывает пару [iv], [ct] ключом [key]; `null` — не тот ключ или испорчено. */
    public fun openWith(key: String, iv: String, ct: String): String? = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(decoder.decode(key), "AES"),
            GCMParameterSpec(TAG_BITS, decoder.decode(iv))
        )
        String(cipher.doFinal(decoder.decode(ct)), Charsets.UTF_8)
    }.getOrNull()

    private fun publicKey(spki: String): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decoder.decode(spki)))

    /** ECDH + HKDF-SHA256 (соль пустая, один блок). */
    private fun derive(private: PrivateKey, public: PublicKey): ByteArray {
        val shared = KeyAgreement.getInstance("ECDH").run {
            init(private)
            doPhase(public, true)
            generateSecret()
        }
        val extract = Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(ByteArray(KEY_BYTES), "HmacSHA256"))
            doFinal(shared)
        }
        val expand = Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(extract, "HmacSHA256"))
            update(INFO.toByteArray(Charsets.UTF_8))
            update(1)
            doFinal()
        }
        return expand.copyOf(KEY_BYTES)
    }
}
