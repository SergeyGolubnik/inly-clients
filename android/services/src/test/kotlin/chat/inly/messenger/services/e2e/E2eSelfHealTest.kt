/*
 * E2eSelfHealTest.kt
 * Inly Android · Services · Тесты · Сквозное шифрование
 *
 * Что проверяет: самовосстановление (C-0064, ADR-068): сеанс разошёлся — получатель видит заглушку и просит
 * переотправить, отправитель начинает новый сеанс и шлёт тот же текст, у получателя появляется текст. Два поломки:
 * получатель потерял сеанс; отправитель откатил хранилище (повтор номера сообщения — Duplicate).
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.EnvelopeInDto
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto
import chat.inly.messenger.services.backend.dto.RetryRequestDto
import chat.inly.messenger.services.backend.dto.RetryTargetDto
import chat.inly.messenger.services.messages.MessageFeedItem
import chat.inly.messenger.services.messages.MessageFeedPage
import chat.inly.messenger.services.messages.MessagesBackend
import chat.inly.messenger.services.messages.OutgoingMessage
import chat.inly.messenger.services.messages.SentMessage
import chat.inly.messenger.services.storage.SecureStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class E2eSelfHealTest {
    /** Хранилище в памяти со снимком (откат). */
    private class Memory : SecureStore {
        val map = mutableMapOf<String, String>()

        override fun get(key: String): String? = map[key]

        override fun set(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
    }

    /** Сервер ключей: одноразовый prekey выдаётся один раз, как на настоящем сервере. */
    private class Keys(
        val account: String,
        val peer: String,
        val all: MutableMap<String, KeysUploadDto>,
    ) : E2eKeysBackend {
        override suspend fun putKeys(keys: KeysUploadDto): BackendResult<Unit> {
            all[account] = keys
            return BackendResult.Success(Unit)
        }

        override suspend fun addPrekeys(keys: PrekeysUploadDto): BackendResult<Unit> = BackendResult.Success(Unit)

        override suspend fun count(): BackendResult<PrekeyCountDto> = BackendResult.Success(PrekeyCountDto(LOTS, LOTS))

        override suspend fun contactBundles(contactId: String): BackendResult<List<BundleDto>> {
            val k = all[peer] ?: return BackendResult.Success(emptyList())
            val prekey = k.prekeys.firstOrNull()
            all[peer] = k.copy(prekeys = k.prekeys.drop(1))
            val bundle = BundleDto(1, k.registrationId, k.identityKey, k.signedPrekey, k.kyberLastResort, prekey)
            return BackendResult.Success(listOf(bundle))
        }

        override suspend fun selfBundles(): BackendResult<List<BundleDto>> = BackendResult.Success(emptyList())
    }

    /** Провод между двумя учётными записями: лента, просьбы и переотправка (как сервер, e2e.md). */
    private class Wire {
        val inbox = mutableMapOf<String, MutableList<MessageFeedItem>>()
        val retries = mutableMapOf<String, MutableList<RetryRequestDto>>()
        var seq = 0L

        fun side(me: String, peer: String): MessagesBackend = object : MessagesBackend {
            override suspend fun feed(since: Long, limit: Int): BackendResult<MessageFeedPage> {
                val items = inbox.remove(me).orEmpty()
                return BackendResult.Success(MessageFeedPage(items, seq, false))
            }

            override suspend fun send(message: OutgoingMessage): BackendResult<SentMessage> {
                val id = "m-${message.clientId}"
                deliver(peer, id, me, checkNotNull(message.envelopes).single())
                return BackendResult.Success(SentMessage(id, seq, null))
            }

            override suspend fun requestRetry(id: String): BackendResult<Boolean> {
                val retry = RetryRequestDto(id, id.removePrefix("m-"), "c-$me", "peer", 1)
                retries.getOrPut(peer) { mutableListOf() } += retry
                return BackendResult.Success(true)
            }

            override suspend fun retries(): BackendResult<List<RetryRequestDto>> =
                BackendResult.Success(retries[me].orEmpty().toList())

            override suspend fun reseal(
                id: String,
                envelopes: List<EnvelopeOutDto>,
                skip: List<RetryTargetDto>,
            ): BackendResult<Unit> {
                retries[me]?.removeAll { it.messageId == id }
                for (envelope in envelopes) deliver(peer, id, me, envelope)
                return BackendResult.Success(Unit)
            }

            override suspend fun acknowledge(ids: List<String>, read: Boolean, cursor: Long?) =
                BackendResult.Success(Unit)
            override suspend fun edit(
                id: String,
                text: String,
                contactId: String,
                mentions: List<chat.inly.messenger.models.messages.ChatMention>,
                linkPreview: chat.inly.messenger.models.messages.LinkPreview?,
                requireSealed: Boolean,
            ) = BackendResult.Success(Unit)
            override suspend fun deleteForEveryone(id: String) = BackendResult.Success(Unit)
            override suspend fun react(id: String, emoji: String?) = BackendResult.Success(Unit)
            override suspend fun pin(id: String, pinned: Boolean) = BackendResult.Success(Unit)
        }

        private fun deliver(to: String, id: String, from: String, envelope: EnvelopeOutDto) {
            seq++
            inbox.getOrPut(to) { mutableListOf() } += MessageFeedItem(
                id = id, seq = seq, contactId = "c-$from", outgoing = false, clientId = null, text = null,
                sourceLanguage = null, targetLanguage = null, replyTo = null, forwarded = false, createdAt = 1,
                editedAt = null, deleted = false, deliveredAt = null, readAt = null, reactionMine = null,
                reactionPeer = null, pinned = null, attachment = null,
                envelope = EnvelopeInDto(envelope.type, envelope.body, envelope.deviceNo),
            )
        }
    }

    private class Chat {
        val all = mutableMapOf<String, KeysUploadDto>()
        val wire = Wire()
        val aliceMemory = Memory()
        val bobMemory = Memory()
        val aliceStore = E2eStore(aliceMemory)
        val alice = SealedMessagesBackend(
            wire.side("alice", "bob"),
            E2eEngine(aliceStore, Keys("alice", "bob", all)) { NOW },
        )
        val bob = SealedMessagesBackend(
            wire.side("bob", "alice"),
            E2eEngine(E2eStore(bobMemory), Keys("bob", "alice", all)) { NOW },
        )

        suspend fun texts(side: SealedMessagesBackend): List<String?> =
            (side.feed(0, 50) as BackendResult.Success).value.items.map { it.text }
    }

    private fun say(id: String, text: String) = OutgoingMessage(id, "c-alice", text, null, null, false, null)

    @Test
    fun `получатель потерял сеанс — заглушка, просьба, переотправка, текст`() = runTest {
        val p = Chat()
        p.texts(p.alice) // ключи Алисы на сервере
        p.bob.send(say("1", "первое"))
        assertEquals(listOf("первое"), p.texts(p.alice))

        p.aliceStore.deleteAllSessions("c-bob") // сеанс у Алисы пропал
        p.bob.send(say("2", "второе"))
        assertEquals(listOf(SealedMessagesBackend.unreadable()), p.texts(p.alice))
        assertEquals(1, p.wire.retries["bob"]?.size)

        p.texts(p.bob) // Боб синхронизируется — отвечает на просьбу новым сеансом
        assertTrue(p.wire.retries["bob"].isNullOrEmpty())
        assertEquals(listOf("второе"), p.texts(p.alice))

        // Дальше — по новому сеансу в обе стороны.
        p.bob.send(say("3", "третье"))
        assertEquals(listOf("третье"), p.texts(p.alice))
    }

    @Test
    fun `отправитель откатил хранилище — Duplicate у получателя, переотправка всё равно доходит`() = runTest {
        val p = Chat()
        p.texts(p.alice)
        p.bob.send(say("1", "первое"))
        assertEquals(listOf("первое"), p.texts(p.alice))

        val snapshot = p.bobMemory.map.toMap()
        p.bob.send(say("2", "второе"))
        assertEquals(listOf("второе"), p.texts(p.alice))
        // Откат: Боб снова шифрует тем же ключом цепочки, у Алисы — повтор номера.
        val sent = p.bobMemory.map.filterKeys { it.startsWith("e2e.sent") }
        p.bobMemory.map.clear()
        p.bobMemory.map.putAll(snapshot + sent)
        p.bob.send(say("3", "третье"))
        assertEquals(listOf(SealedMessagesBackend.unreadable()), p.texts(p.alice))

        p.texts(p.bob)
        assertEquals(listOf("третье"), p.texts(p.alice))
    }

    @Test
    fun `содержимое для переотправки живёт 7 дней`() = runTest {
        var now = NOW
        val engine = E2eEngine(E2eStore(Memory()), Keys("bob", "alice", mutableMapOf())) { now }
        engine.keepSent(listOf("k1", "id1"), "привет".toByteArray())
        assertEquals("привет", engine.sentContent("id1")?.decodeToString())
        assertEquals("привет", engine.sentContent(null, "k1")?.decodeToString())
        now += 8 * 86_400L
        assertEquals(null, engine.sentContent("id1", "k1"))
    }

    private companion object {
        const val LOTS = 100
        const val NOW = 1_000_000L
    }
}
