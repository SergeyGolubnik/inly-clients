/*
 * HttpRecoveryServiceTest.kt
 * Inly Android · Services · Резервная фраза · тесты
 *
 * Что делает: проверяет — включение шлёт только recovery_id и verifier; восстановление удаляет пустую учётную
 * запись, меняет
 * ключ, подписывает строку inly-recover-v1 новым ключом и сохраняет id телефона и токен; отказ сервера — без
 * сохранения.
 * Зачем: фраза и ключи обязаны совпадать с iOS и сервером (ADR-069).
 * Связи: HttpRecoveryService, DeviceIdentity, MemoryDeviceKey, FakeBackendTransport.
 */

package chat.inly.messenger.services.recovery

import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendRequest
import chat.inly.messenger.services.backend.BackendResponse
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.DeviceIdentity
import chat.inly.messenger.services.backend.FakeBackendTransport
import chat.inly.messenger.services.backend.HttpBackendClient
import chat.inly.messenger.services.backend.MemoryDeviceKey
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.testing.FakeDispatcherProvider
import chat.inly.messenger.services.testing.InMemorySecureStore
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** Резервная фраза поверх фейкового сервера. */
class HttpRecoveryServiceTest {
    private val store = InMemorySecureStore()
    private val key = MemoryDeviceKey()
    private var recoverStatus = 200
    private var afterCalls = 0
    private val transport = FakeBackendTransport { request -> reply(request) }

    /** Включение: тело — recovery_id и verifier по векторам, фразы в запросе нет. */
    @Test
    fun enableSendsOnlyIdAndVerifier() = runTest {
        val words = "legal winner thank year wave sausage worth useful legal winner thank yellow".split(" ")
        assertEquals(BackendResult.Success(Unit), service().enable(words))
        val put = transport.requests.last { it.method == "PUT" }
        val body = BackendJson.format.decodeFromString(RecoverySetRequest.serializer(), put.body.orEmpty())
        assertEquals(RecoverySetRequest("xEZyr10sMf-v4AvQ21C1ug", "xzpfzs9Bd0uOQIrxdnNJ_mJCY4aoZ6wCTZC44V69Qvc"), body)
        assertTrue(put.body.orEmpty().contains("legal").not())
    }

    /** Восстановление: пустая учётная запись удалена, ключ новый, подпись новым ключом, id и токен сохранены. */
    @Test
    fun recoverRotatesKeyAndAdopts() = runTest {
        store.set(StorageKeys.Secure.DEVICE_ID, "fresh-id")
        store.set(StorageKeys.Secure.DEVICE_TOKEN, "fresh-token")
        val phrase = RecoveryPhrase.check(VALID) as PhraseCheck.Valid
        val oldKey = key.publicKey()
        assertEquals(BackendResult.Success(Unit), service().recover(phrase))
        // Учётная запись этого телефона не удаляется (ERR-0087).
        assertTrue(!transport.paths().contains(BackendEndpoint.DELETE))
        assertEquals(1, key.rotations)
        assertTrue(!oldKey.contentEquals(key.publicKey()))
        val sent = BackendJson.format.decodeFromString(
            AuthRecoverRequest.serializer(),
            transport.requests.last { it.url.endsWith(BackendEndpoint.AUTH_RECOVER) }.body.orEmpty(),
        )
        assertEquals(Base64.getUrlEncoder().withoutPadding().encodeToString(key.publicKey()), sent.publicKey)
        // Строка, которую подписывает новый ключ.
        val signed = "inly-recover-v1\nc-1\n${sent.publicKey}\n${sent.recoveryId}"
        assertTrue(verify(sent.publicKey, signed, sent.signature))
        assertEquals(PHONE_ID, store.values[StorageKeys.Secure.DEVICE_ID])
        assertEquals("recovered-token", store.values[StorageKeys.Secure.DEVICE_TOKEN])
        assertEquals(1, afterCalls)
    }

    /** Фраза не подошла: id и токен не сохранены, «после восстановления» не зовётся. */
    @Test
    fun recoverRefused() = runTest {
        recoverStatus = 401
        val result = service().recover(RecoveryPhrase.check(VALID) as PhraseCheck.Valid)
        assertTrue(result is BackendResult.Failure)
        assertNull(store.values[StorageKeys.Secure.DEVICE_ID])
        assertEquals(0, afterCalls)
    }

    private fun TestScope.service(): HttpRecoveryService {
        val dispatchers = FakeDispatcherProvider(StandardTestDispatcher(testScheduler))
        val identity = DeviceIdentity(store, key, dispatchers)
        val client = HttpBackendClient(transport = transport, identity = identity, baseUrl = { "https://example.test" })
        return HttpRecoveryService(
            gateway = client.gateway,
            anonymousPost = client.anonymousPost,
            identity = identity,
            afterRecovery = { afterCalls += 1 },
        )
    }

    private fun reply(request: BackendRequest): BackendResponse = when {
        request.url.endsWith(BackendEndpoint.AUTH_CHALLENGE) -> BackendResponse(200, CHALLENGE)
        request.url.endsWith(BackendEndpoint.AUTH_RECOVER) ->
            if (recoverStatus == 200) {
                BackendResponse(200, RECOVERED)
            } else {
                BackendResponse(recoverStatus, """{"code":"recovery_invalid","error":"x"}""")
            }
        request.url.endsWith(BackendEndpoint.DELETE) -> BackendResponse(200, """{"deleted":true}""")
        request.url.endsWith(BackendEndpoint.ACCOUNT_RECOVERY) -> BackendResponse(204, "")
        else -> BackendResponse(200, """{"device_id":"x","account_id":"x","token":"t","token_expires_at":0}""")
    }

    private fun verify(publicKey: String, text: String, signature: String): Boolean {
        // Открытый ключ из SPKI.
        val spec = X509EncodedKeySpec(Base64.getUrlDecoder().decode(publicKey))
        // Ключ проверки подписи.
        val pub = KeyFactory.getInstance("EC").generatePublic(spec)
        return Signature.getInstance("SHA256withECDSA").run {
            initVerify(pub)
            update(text.toByteArray())
            verify(Base64.getUrlDecoder().decode(signature))
        }
    }

    private companion object {
        const val PHONE_ID = "11111111-2222-3333-4444-555555555555"
        const val VALID = "zoo zoo zoo zoo zoo zoo zoo zoo zoo zoo zoo wrong"

        /** Ответ challenge. */
        const val CHALLENGE = """{"challenge":"c-1","expires_at":0}"""

        /** Ответ восстановления. */
        const val RECOVERED =
            """{"device_id":"$PHONE_ID","account_id":"a","token":"recovered-token","token_expires_at":0}"""
    }
}
