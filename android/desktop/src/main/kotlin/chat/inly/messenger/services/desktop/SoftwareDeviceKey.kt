// Ключ устройства десктопа (C-0027 Ф2): EC P-256 (как KeystoreDeviceKey на Android), закрытая часть — PKCS#8
// в FileSecureStore. Подпись SHA256withECDSA, открытый ключ — SPKI DER: сервер проверяет одинаково (F01).
package chat.inly.messenger.services.desktop

import chat.inly.messenger.services.backend.DeviceKey
import chat.inly.messenger.services.storage.SecureStore
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.ECPrivateKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

internal class SoftwareDeviceKey(private val store: SecureStore) : DeviceKey {
    override fun publicKey(): ByteArray = pair().public.encoded

    override fun sign(data: ByteArray): ByteArray = Signature.getInstance(ALGORITHM).run {
        initSign(pair().private)
        update(data)
        sign()
    }

    override fun agreementKey(): java.security.PrivateKey = pair().private

    @Synchronized
    private fun pair(): KeyPair {
        val priv = store.get(PRIVATE)
        val pub = store.get(PUBLIC)
        val factory = KeyFactory.getInstance("EC")
        if (priv != null && pub != null) {
            return KeyPair(
                factory.generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(pub))),
                factory.generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(priv))) as ECPrivateKey,
            )
        }
        val pair = KeyPairGenerator.getInstance("EC").run { initialize(ECGenParameterSpec(CURVE)); generateKeyPair() }
        store.set(PUBLIC, Base64.getEncoder().encodeToString(pair.public.encoded))
        store.set(PRIVATE, Base64.getEncoder().encodeToString(pair.private.encoded))
        return pair
    }

    private companion object {
        const val CURVE = "secp256r1"
        const val ALGORITHM = "SHA256withECDSA"
        const val PRIVATE = "device.key.private"
        const val PUBLIC = "device.key.public"
    }
}
