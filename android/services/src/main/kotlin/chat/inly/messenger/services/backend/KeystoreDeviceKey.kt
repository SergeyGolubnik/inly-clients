/*
 * KeystoreDeviceKey.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: ключ устройства ECDSA P-256 в Android Keystore: создаётся при первом обращении, неэкспортируемый.
 * Зачем: закрытый ключ не покидает телефон — вход нельзя скопировать (ADR-013).
 * Связи: реализует DeviceKey; создаёт ServicesGraph.
 */

package chat.inly.messenger.services.backend

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** Ключ в Android Keystore: создаётся при первом обращении, неэкспортируемый. */
internal class KeystoreDeviceKey : DeviceKey {
    /** Открытый ключ из сертификата записи Keystore: SPKI DER. */
    override fun publicKey(): ByteArray = entry().certificate.publicKey.encoded

    /** Подпись закрытым ключом Keystore. */
    override fun sign(data: ByteArray): ByteArray = Signature.getInstance(ALGORITHM).run {
        initSign(entry().privateKey)
        update(data)
        sign()
    }

    /** Стирает запись: следующее обращение создаст новый ключ (восстановление по фразе, C-0050). */
    @Synchronized
    override fun rotate() {
        KeyStore.getInstance(KEYSTORE).apply { load(null) }.deleteEntry(ALIAS)
    }

    /** Запись ключа; нет — создаётся. */
    @Synchronized
    private fun entry(): KeyStore.PrivateKeyEntry {
        // Хранилище ключей Android.
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.PrivateKeyEntry)?.let { return it }
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEYSTORE).run {
            initialize(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec(CURVE))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build(),
            )
            generateKeyPair()
        }
        return store.getEntry(ALIAS, null) as KeyStore.PrivateKeyEntry
    }

    /** Постоянные значения ключа. */
    private companion object {
        /** Хранилище ключей Android. */
        const val KEYSTORE = "AndroidKeyStore"

        /** Имя ключа в хранилище. */
        const val ALIAS = "inly.device.key"

        /** Кривая P-256. */
        const val CURVE = "secp256r1"

        /** Алгоритм подписи. */
        const val ALGORITHM = "SHA256withECDSA"
    }
}
