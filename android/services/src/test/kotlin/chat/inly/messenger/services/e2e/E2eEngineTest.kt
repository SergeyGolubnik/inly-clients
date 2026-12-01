/*
 * E2eEngineTest.kt
 * Inly Android · Services · Тесты · Сквозное шифрование
 *
 * Что проверяет: движки двух учётных записей (у Боба — телефон и десктоп) через фейковый сервер ключей: загрузка
 * ключей, связки, первый конверт prekey и дальше whisper, ответ, копия своим устройствам, повтор того же конверта,
 * переустановка собеседника (новый identity), E2E выключено на сервере (C-0049, protocol/e2e.md).
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.EnvelopeInDto
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto
import chat.inly.messenger.services.storage.SecureStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class E2eEngineTest {
    /** Хранилище в памяти. */
    private class MemoryStore : SecureStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String): String? = map[key]
        override fun set(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
    }

    /** Сервер ключей: устройства по (учётная запись, номер). */
    private class KeyServer {
        var enabled = true
        val keys = mutableMapOf<Pair<String, Int>, KeysUploadDto>()
        val prekeys = mutableMapOf<Pair<String, Int>, MutableList<PrekeyDto>>()
        val kyber = mutableMapOf<Pair<String, Int>, MutableList<SignedKeyDto>>()

        fun take(account: String, except: Int? = null): List<BundleDto> = keys.keys.filter {
            it.first == account && it.second != except
        }
            .sortedBy { it.second }.map { id ->
                val k = keys.getValue(id)
                BundleDto(
                    deviceNo = id.second,
                    registrationId = k.registrationId,
                    identityKey = k.identityKey,
                    signedPrekey = k.signedPrekey,
                    kyberPrekey = kyber[id]?.removeFirstOrNull() ?: k.kyberLastResort,
                    prekey = prekeys[id]?.removeFirstOrNull(),
                )
            }
    }

    /** Устройство учётной записи [account] с номером [no]; собеседник для него — [peer]. */
    private class Device(val server: KeyServer, val account: String, val no: Int, val peer: String) : E2eKeysBackend {
        val secure = MemoryStore()
        val engine = E2eEngine(E2eStore(secure), this) { 1_000_000L }
        private val off = BackendResult.Failure(BackendError.Http(503, BackendErrorCode.E2E_OFF, "off"))
        private val id get() = account to no

        override suspend fun putKeys(keys: KeysUploadDto): BackendResult<Unit> {
            if (!server.enabled) return off
            val before = server.keys[id]
            if (before?.identityKey != keys.identityKey) {
                server.prekeys.remove(id)
                server.kyber.remove(id)
            }
            server.keys[id] = keys
            server.prekeys.getOrPut(id) { mutableListOf() } += keys.prekeys
            server.kyber.getOrPut(id) { mutableListOf() } += keys.kyberPrekeys
            return BackendResult.Success(Unit)
        }

        override suspend fun addPrekeys(keys: PrekeysUploadDto): BackendResult<Unit> {
            server.prekeys.getOrPut(id) { mutableListOf() } += keys.prekeys
            server.kyber.getOrPut(id) { mutableListOf() } += keys.kyberPrekeys
            return BackendResult.Success(Unit)
        }

        override suspend fun count(): BackendResult<PrekeyCountDto> = if (!server.enabled) {
            off
        } else {
            BackendResult.Success(PrekeyCountDto(server.prekeys[id]?.size ?: 0, server.kyber[id]?.size ?: 0))
        }

        override suspend fun contactBundles(contactId: String): BackendResult<List<BundleDto>> =
            BackendResult.Success(server.take(peer))

        override suspend fun selfBundles(): BackendResult<List<BundleDto>> = BackendResult.Success(
            server.take(account, except = no)
        )
    }

    /** Конверт, адресованный устройству [to] ([peerSide] — собеседнику, иначе моему). */
    private fun List<EnvelopeOutDto>.forDevice(no: Int, self: Boolean, from: Int) =
        single { it.deviceNo == no && it.to == if (self) "self" else "peer" }.let {
            EnvelopeInDto(
                it.type,
                it.body,
                from
            )
        }

    @Test
    fun `переписка телефон ↔ телефон и десктоп, копия себе, повтор, переустановка`() = runTest {
        val server = KeyServer()
        val alice = Device(server, "alice", 1, peer = "bob")
        val bobPhone = Device(server, "bob", 1, peer = "alice")
        val bobDesk = Device(server, "bob", 2, peer = "alice")
        for (d in listOf(alice, bobPhone, bobDesk)) assertTrue(d.engine.ready())

        // Алиса → Боб: конверт на оба устройства Боба, первый — prekey.
        val hi = "привет".toByteArray()
        val sealed = alice.engine.seal("c-bob", hi) as SealOutcome.Sealed
        assertEquals(listOf(1, 2), sealed.envelopes.map { it.deviceNo })
        assertTrue(sealed.envelopes.all { it.type == "prekey" && it.to == "peer" })
        val toPhone = sealed.envelopes.forDevice(1, self = false, from = 1)
        assertArrayEquals(hi, bobPhone.engine.open("c-alice", false, toPhone))
        assertArrayEquals(hi, bobDesk.engine.open("c-alice", false, sealed.envelopes.forDevice(2, false, 1)))
        // Повтор ленты до квитанции — то же содержимое без второй расшифровки.
        assertArrayEquals(hi, bobPhone.engine.open("c-alice", false, toPhone))

        // Ответ с десктопа Боба: Алисе и копия телефону Боба.
        val back = "ок".toByteArray()
        val reply = bobDesk.engine.seal("c-alice", back) as SealOutcome.Sealed
        assertEquals(setOf("peer" to 1, "self" to 1), reply.envelopes.map { it.to to it.deviceNo }.toSet())
        assertArrayEquals(back, alice.engine.open("c-bob", false, reply.envelopes.forDevice(1, false, 2)))
        assertArrayEquals(back, bobPhone.engine.open("c-alice", true, reply.envelopes.forDevice(1, true, 2)))

        // Дальше Алиса пишет телефону Боба уже whisper.
        val next = alice.engine.seal("c-bob", "ещё".toByteArray()) as SealOutcome.Sealed
        assertEquals("whisper", next.envelopes.single { it.deviceNo == 2 }.type)
        assertArrayEquals(
            "ещё".toByteArray(),
            bobDesk.engine.open("c-alice", false, next.envelopes.forDevice(2, false, 1))
        )

        // Боб переустановил телефон: новый identity; Алиса после keys_changed строит новый сеанс.
        val bobNew = Device(server, "bob", 1, peer = "alice")
        assertTrue(bobNew.engine.ready())
        alice.engine.forgetDevices("c-bob")
        val fresh = alice.engine.seal("c-bob", "снова".toByteArray()) as SealOutcome.Sealed
        assertEquals("prekey", fresh.envelopes.single { it.deviceNo == 1 }.type)
        assertArrayEquals(
            "снова".toByteArray(),
            bobNew.engine.open("c-alice", false, fresh.envelopes.forDevice(1, false, 1))
        )
        // Старая установка Боба конверт новому ключу не расшифрует.
        assertNull(bobPhone.engine.open("c-alice", false, fresh.envelopes.forDevice(1, false, 1)))
    }

    @Test
    fun `выключено на сервере или у собеседника нет ключей — открыто`() = runTest {
        val server = KeyServer()
        val alice = Device(server, "alice", 1, peer = "bob")
        assertTrue(alice.engine.ready())
        assertTrue(alice.engine.seal("c-bob", byteArrayOf(1)) is SealOutcome.Plain)
        val off = KeyServer().apply { enabled = false }
        val carol = Device(off, "carol", 1, peer = "bob")
        assertTrue(!carol.engine.ready())
        assertTrue(carol.engine.seal("c-bob", byteArrayOf(1)) is SealOutcome.Plain)
    }

    /** ERR-0077: компьютер перепривязан под тем же номером с новым ключом; собеседник помнит сеанс со старым. */
    @Test
    fun `новый компьютер под старым номером пишет собеседнику`() = runTest {
        val server = KeyServer()
        val alice = Device(server, "alice", 1, peer = "bob")
        val bobPhone = Device(server, "bob", 1, peer = "alice")
        val oldDesk = Device(server, "bob", 3, peer = "alice")
        for (d in listOf(alice, bobPhone, oldDesk)) assertTrue(d.engine.ready())
        // Переписка со старым компьютером: у Алисы сеанс с bob.3.
        val a1 = alice.engine.seal("c-bob", "1".toByteArray()) as SealOutcome.Sealed
        oldDesk.engine.open("c-alice", false, a1.envelopes.forDevice(3, false, 1))
        val d1 = oldDesk.engine.seal("c-alice", "2".toByteArray()) as SealOutcome.Sealed
        assertArrayEquals("2".toByteArray(), alice.engine.open("c-bob", false, d1.envelopes.forDevice(1, false, 3)))
        // Новый компьютер, тот же номер 3, новый ключ.
        val newDesk = Device(server, "bob", 3, peer = "alice")
        assertTrue(newDesk.engine.ready())
        // Алиса пишет первой (как Galaxy → Mac) — кэш устройств сброшен событием keys_changed.
        alice.engine.forgetDevices("c-bob")
        val a2 = alice.engine.seal("c-bob", "3".toByteArray()) as SealOutcome.Sealed
        assertArrayEquals("3".toByteArray(), newDesk.engine.open("c-alice", false, a2.envelopes.forDevice(3, false, 1)))
        // Ответ нового компьютера Алисе.
        val d2 = newDesk.engine.seal("c-alice", "4".toByteArray()) as SealOutcome.Sealed
        assertArrayEquals("4".toByteArray(), alice.engine.open("c-bob", false, d2.envelopes.forDevice(1, false, 3)))
    }
}
