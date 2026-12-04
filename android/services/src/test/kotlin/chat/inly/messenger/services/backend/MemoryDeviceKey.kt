/*
 * MemoryDeviceKey.kt
 * Inly Android · Services · тесты
 *
 * Что делает: ключ устройства P-256 в памяти процесса вместо Android Keystore.
 * Зачем: юнит-тесты идут без Android Keystore.
 * Связи: реализует DeviceKey для тестов клиента сервера.
 */

package chat.inly.messenger.services.backend

import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** Ключ в памяти процесса. */
internal class MemoryDeviceKey : DeviceKey {
    /** Пара ключей теста. */
    private var pair = newPair()

    /** Сколько раз ключ меняли (восстановление по фразе). */
    var rotations = 0
        private set

    /** Новая пара вместо прежней. */
    override fun rotate() {
        pair = newPair()
        rotations += 1
    }

    private fun newPair() = KeyPairGenerator.getInstance("EC")
        .apply { initialize(ECGenParameterSpec("secp256r1")) }
        .generateKeyPair()

    /** Открытый ключ: SPKI DER. */
    override fun publicKey(): ByteArray = pair.public.encoded

    /** Подпись SHA256withECDSA. */
    override fun sign(data: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run {
        initSign(pair.private)
        update(data)
        sign()
    }
}
