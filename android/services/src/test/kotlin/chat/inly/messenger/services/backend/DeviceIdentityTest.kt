/*
 * DeviceIdentityTest.kt
 * Inly Android · Services · Тесты · Идентичность устройства
 *
 * Что делает: проверяет идентичность устройства: id от сервера, подпись ключом устройства, повторный вход после
 * перезапуска тем же ключом, токен сбрасывается только если он тот самый, вход — один на параллельные запросы.
 * Зачем: ошибка здесь — пользователь теряет доступ к своему аккаунту.
 * Связи: проверяет DeviceIdentity с InMemorySecureStore и FakeDispatcherProvider.
 */

package chat.inly.messenger.services.backend

import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.services.testing.FakeDispatcherProvider
import chat.inly.messenger.services.testing.InMemorySecureStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты идентичности устройства. */
class DeviceIdentityTest {
    /** Секретное хранилище в памяти. */
    private val store = InMemorySecureStore()

    /** Ключ устройства теста. */
    private val key = MemoryDeviceKey()

    /** Id устройства выдаёт сервер: до регистрации его нет, после — переживает «перезапуск». */
    @Test
    fun deviceIdIsStoredFromServer() = runTest {
        assertNull(identity().deviceId())
        identity().setDeviceId("7d1f0c2e-3b4a-4c5d-8e9f-0a1b2c3d4e5f")
        assertEquals("7d1f0c2e-3b4a-4c5d-8e9f-0a1b2c3d4e5f", identity().deviceId()?.value)
        assertEquals("7d1f0c2e-3b4a-4c5d-8e9f-0a1b2c3d4e5f", store.values[StorageKeys.Secure.DEVICE_ID])
    }

    /** Подпись строки входа проверяется открытым ключом устройства (ECDSA P-256, SHA-256). */
    @Test
    fun signatureVerifiesWithPublicKey() = runTest {
        // Идентичность устройства теста.
        val identity = identity()
        // Декодер base64url.
        val decoder = java.util.Base64.getUrlDecoder()
        // Открытый ключ устройства.
        val publicKey = java.security.KeyFactory.getInstance("EC")
            .generatePublic(java.security.spec.X509EncodedKeySpec(decoder.decode(identity.publicKey())))
        // Подпись строки входа.
        val signature = decoder.decode(identity.sign("c-1", "subject"))
        // Проверка подписи открытым ключом.
        val verifier = java.security.Signature.getInstance("SHA256withECDSA").apply {
            initVerify(publicKey)
            update("inly-auth-v1\nc-1\nsubject".toByteArray())
        }
        assertTrue(verifier.verify(signature))
        assertFalse(identity.publicKey().contains('='))
    }

    /**
     * С2 (F01) · Повторный вход: после перезапуска приложения id устройства и ключ прежние, сервер выдаёт новый
     * токен входом по ключу, регистрации заново нет.
     */
    @Test
    fun `С2 повторный вход тем же ключом`() = runTest {
        // Дано: устройство уже регистрировалось; токена нет (приложение убито, сервер его не помнит).
        identity().setDeviceId(FakeAuth.DEVICE_ID)
        // Открытый ключ до перезапуска.
        val publicKey = identity().publicKey()

        // Когда: приложение запущено заново и просит токен.
        val restarted = identity()
        var logins = 0
        val result = restarted.tokenOrRegister {
            // Известное устройство входит подписью: id уже есть, поэтому клиент берёт `/v1/auth/token`,
            // а не регистрацию.
            assertEquals(FakeAuth.DEVICE_ID, restarted.deviceId()?.value)
            logins += 1
            BackendResult.Success("token-2")
        }

        // Тогда: новый токен сохранён, id и ключ те же — это прежний пользователь.
        assertEquals(BackendResult.Success("token-2"), result)
        assertEquals(1, logins)
        assertEquals("token-2", restarted.deviceToken())
        assertEquals(FakeAuth.DEVICE_ID, restarted.deviceId()?.value)
        assertEquals(publicKey, restarted.publicKey())
    }

    /** Токен сбрасывается, только если он всё ещё тот, который отверг сервер. */
    @Test
    fun clearTokenOnlyIfEqual() = runTest {
        // Дано: сохранён токен.
        val identity = identity()
        store.set(StorageKeys.Secure.DEVICE_TOKEN, "fresh")

        // Когда: сбрасывают устаревший токен — ничего не меняется; сбрасывают текущий — он стирается.
        identity.clearToken(ifEqual = "stale")
        assertEquals("fresh", identity.deviceToken())
        identity.clearToken(ifEqual = "fresh")

        // Тогда: токена нет.
        assertNull(identity.deviceToken())
    }

    /** Параллельные запросы регистрируют устройство один раз и получают один токен. */
    @Test
    fun parallelCallersRegisterOnce() = runTest {
        // Дано: регистрация занимает время.
        val identity = identity()
        var registrations = 0

        // Когда: три запроса одновременно просят токен.
        val tokens = List(PARALLEL_CALLERS) {
            async {
                identity.tokenOrRegister {
                    registrations += 1
                    delay(REGISTRATION_MILLIS)
                    BackendResult.Success("token-$registrations")
                }
            }
        }.awaitAll()

        // Тогда: регистрация одна, токен у всех один и он сохранён.
        assertEquals(1, registrations)
        assertEquals(List(PARALLEL_CALLERS) { BackendResult.Success("token-1") }, tokens)
        assertEquals("token-1", identity.deviceToken())
    }

    /** Неудачная регистрация токен не сохраняет: следующий запрос попробует снова. */
    @Test
    fun failedRegistrationIsRetriedNextTime() = runTest {
        // Дано: первая регистрация упёрлась в сеть.
        val identity = identity()
        val failed = identity.tokenOrRegister { BackendResult.Failure(BackendError.Network) }

        // Когда: следующий запрос регистрируется снова.
        val retried = identity.tokenOrRegister { BackendResult.Success("token") }

        // Тогда: ошибка вернулась как есть, а вторая попытка дала токен.
        assertEquals(BackendResult.Failure(BackendError.Network), failed)
        assertEquals(BackendResult.Success("token"), retried)
    }

    /** Идентичность на хранилище теста; диспетчер ввода-вывода — диспетчер теста. */
    private fun TestScope.identity(): DeviceIdentity =
        DeviceIdentity(store, key, FakeDispatcherProvider(StandardTestDispatcher(testScheduler)))

    /** Данные тестов. */
    private companion object {
        /** Сколько запросов идёт одновременно. */
        const val PARALLEL_CALLERS = 3

        /** Сколько длится регистрация, мс (виртуальное время теста). */
        const val REGISTRATION_MILLIS = 50L
    }
}
