/*
 * AutoRestoreTest.kt
 * Inly Android · Тесты · Автоматический возврат
 *
 * Что проверяет: ключ создаётся один раз, досылается после обрыва, заменяется после возврата, чужие ключи не трогаются,
 * копию переписки открывает и авто-ключ, и записанная фраза (C-0125, ADR-114).
 * Зачем: ошибка здесь лишает человека аккаунта.
 * Связи: AutoRestore, BackupKeyStore, FakeBackendTransport.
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
import chat.inly.messenger.services.backup.BackupKeyStore
import chat.inly.messenger.services.testing.FakeDispatcherProvider
import chat.inly.messenger.services.testing.InMemorySecureStore
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Автоматический возврат поверх хранилища в памяти и фейкового сервера. */
class AutoRestoreTest {
    private val store = InMemorySecureStore()
    private val keys = BackupKeyStore(store)
    private val vault = MemoryVault()
    private var status = 204
    private var name = "Аня"
    private val transport = FakeBackendTransport { request -> reply(request) }

    /** Первый запуск создаёт ключ, второй ничего не шлёт; секрета в запросе нет. */
    @Test
    fun createsOnce() = runTest {
        signIn("phone-1")
        val service = service()
        service.ensure()
        service.ensure()
        val key = vault.keys.single()
        val sent = autoRequests().single()
        val body = BackendJson.format.decodeFromString(RecoverySetRequest.serializer(), sent.body.orEmpty())
        assertEquals(key.id, body.recoveryId)
        assertEquals("Аня", key.name)
        assertEquals("PUT", sent.method)
    }

    /** Аккаунта ещё нет: ничего не создаётся. */
    @Test
    fun waitsForAccount() = runTest {
        service().ensure()
        assertTrue(vault.keys.isEmpty())
        assertTrue(autoRequests().isEmpty())
    }

    /** Ответ потерялся: ключ остаётся в хранилище и уходит ещё раз тот же самый. */
    @Test
    fun resendsSameKeyAfterFailure() = runTest {
        signIn("phone-1")
        status = 500
        service().ensure()
        val saved = vault.keys.single().id
        assertNull(store.get(StorageKeys.Secure.AUTO_RECOVERY_OWNER))
        status = 204
        service().ensure()
        assertEquals(saved, vault.keys.single().id)
        assertEquals(saved, store.get(StorageKeys.Secure.AUTO_RECOVERY_ID))
    }

    /** Возврат на новом телефоне: ключ заменён своим, ключ другого аккаунта на месте. */
    @Test
    fun replacesUsedKeyAndKeepsForeign() = runTest {
        val used = key(1)
        val foreign = key(2)
        vault.keys += listOf(used, foreign)
        val recovery = object : RecoveryService by RefusingRecovery {
            override suspend fun recover(phrase: PhraseCheck.Valid): BackendResult<Unit> {
                signIn("phone-1")
                return BackendResult.Success(Unit)
            }
        }
        val service = service(recovery)
        assertEquals(BackendResult.Success(Unit), service.recover(used))
        service.ensure()
        assertFalse(vault.keys.any { it.id == used.id })
        assertTrue(vault.keys.any { it.id == foreign.id })
        assertEquals(2, vault.keys.size)
    }

    /** Хранить негде: ключ прежнего телефона снимается на сервере один раз. */
    @Test
    fun dropsServerKeyWithoutVault() = runTest {
        signIn("phone-1")
        vault.available = false
        val service = service()
        service.ensure()
        service.ensure()
        assertEquals(listOf("DELETE"), autoRequests().map { it.method })
    }

    /** Имя сменили: меняется только подпись, секрет и сервер — нет. */
    @Test
    fun renames() = runTest {
        signIn("phone-1")
        service().ensure()
        val id = vault.keys.single().id
        name = "Анна"
        service().ensure()
        assertEquals("Анна", vault.keys.single().name)
        assertEquals(id, vault.keys.single().id)
        assertEquals(1, autoRequests().size)
    }

    /** Удаление аккаунта убирает свой ключ и обёртку копии. */
    @Test
    fun forgets() = runTest {
        signIn("phone-1")
        val foreign = key(2)
        vault.keys += foreign
        val service = service()
        service.ensure()
        assertEquals(listOf("auto"), keys.wraps().map { it.type })
        service.forget()
        assertEquals(listOf(foreign.id), vault.keys.map { it.id })
        assertTrue(keys.wraps().isEmpty())
    }

    /** Копию открывают оба ключа; после возврата новый телефон сохраняет обёртку записанной фразы. */
    @Test
    fun bothKeysOpenBackup() = runTest {
        val auto = RecoveryPhrase.backupKey(ByteArray(16) { 1 })
        val phrase = RecoveryPhrase.backupKey(ByteArray(16) { 2 })
        keys.wrapWithPhrase(phrase)
        keys.setAutoKey(auto)
        val wraps = keys.wraps()
        val mbk = keys.mbk()
        assertArrayEquals(mbk, keys.unwrap(auto, wraps))
        assertArrayEquals(mbk, keys.unwrap(phrase, wraps))
        val next = BackupKeyStore(InMemorySecureStore())
        next.setAutoKey(RecoveryPhrase.backupKey(ByteArray(16) { 3 }))
        next.adopt(mbk, wraps)
        assertArrayEquals(mbk, next.mbk())
        assertArrayEquals(mbk, next.unwrap(phrase, next.wraps()))
        assertNull(next.unwrap(auto, next.wraps()))
    }

    private fun signIn(id: String) {
        store.set(StorageKeys.Secure.DEVICE_ID, id)
        store.set(StorageKeys.Secure.DEVICE_TOKEN, "token")
    }

    private fun key(seed: Int) = AutoKey(ByteArray(16) { seed.toByte() }, "", 1)

    private fun autoRequests() = transport.requests.filter { it.url.endsWith(BackendEndpoint.ACCOUNT_RECOVERY_AUTO) }

    private fun reply(request: BackendRequest): BackendResponse =
        if (request.url.endsWith(BackendEndpoint.ACCOUNT_RECOVERY_AUTO)) {
            BackendResponse(status, if (status == 204) "" else """{"code":"internal","error":"x"}""")
        } else {
            BackendResponse(200, "{}")
        }

    private fun TestScope.service(recovery: RecoveryService = RefusingRecovery): AutoRestore {
        val identity =
            DeviceIdentity(store, MemoryDeviceKey(), FakeDispatcherProvider(StandardTestDispatcher(testScheduler)))
        val client = HttpBackendClient(transport = transport, identity = identity, baseUrl = { "https://example.test" })
        return AutoRestore(client.gateway, { recovery }, vault, store, keys, { identity.deviceId()?.value }, { name })
    }

    /** Хранилище в памяти. */
    private class MemoryVault : AutoKeyVault {
        val keys = mutableListOf<AutoKey>()
        var available = true

        override suspend fun available() = available

        override suspend fun list(): List<AutoKey> = keys.toList()

        override suspend fun save(key: AutoKey): Boolean {
            keys.removeAll { it.id == key.id }
            return keys.add(key)
        }

        override suspend fun remove(id: String) {
            keys.removeAll { it.id == id }
        }
    }

    /** Фраза в этих тестах не нужна. */
    private object RefusingRecovery : RecoveryService {
        override suspend fun status() = error("не нужно")

        override suspend fun enable(words: List<String>) = error("не нужно")

        override suspend fun disable() = error("не нужно")

        override suspend fun recover(phrase: PhraseCheck.Valid): BackendResult<Unit> = error("не нужно")
    }
}
