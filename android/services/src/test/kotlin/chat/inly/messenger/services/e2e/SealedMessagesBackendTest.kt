/*
 * SealedMessagesBackendTest.kt
 * Inly Android · Services · Тесты · Сквозное шифрование
 *
 * Что проверяет: обёртка сервера сообщений шифрует текст отправки и правки конвертами, а ленту расшифровывает в
 * обычный текст; у собеседника без ключей — открыто; devices_mismatch — повтор с новыми связками (C-0049).
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.models.messages.ArrivalKind
import chat.inly.messenger.models.messages.ArrivalMark
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.models.messages.SosKind
import chat.inly.messenger.models.messages.SosMark
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.EnvelopeInDto
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto
import chat.inly.messenger.services.messages.AttachmentUpload
import chat.inly.messenger.services.messages.FakeAttachmentsBackend
import chat.inly.messenger.services.messages.FakeMessagesBackend
import chat.inly.messenger.services.messages.LocationUpdate
import chat.inly.messenger.services.messages.MessageFeedItem
import chat.inly.messenger.services.messages.MessageFeedPage
import chat.inly.messenger.services.messages.OutgoingMessage
import chat.inly.messenger.services.storage.SecureStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SealedMessagesBackendTest {
    /** Хранилище в памяти. */
    private class Memory : SecureStore {
        private val map = mutableMapOf<String, String>()

        override fun get(key: String): String? = map[key]

        override fun set(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
    }

    /** Сервер ключей на две учётные записи по одному устройству. */
    private class Keys(
        val account: String,
        val peer: String,
        val all: MutableMap<String, KeysUploadDto>
    ) : E2eKeysBackend {
        var bundlesAsked = 0

        /** Запрос ключей недоступен. */
        var offline = false

        override suspend fun putKeys(keys: KeysUploadDto): BackendResult<Unit> {
            all[account] = keys
            return BackendResult.Success(Unit)
        }

        override suspend fun addPrekeys(keys: PrekeysUploadDto): BackendResult<Unit> = BackendResult.Success(Unit)

        override suspend fun count(): BackendResult<PrekeyCountDto> = BackendResult.Success(PrekeyCountDto(LOTS, LOTS))

        override suspend fun contactBundles(contactId: String): BackendResult<List<BundleDto>> {
            bundlesAsked++
            if (offline) return BackendResult.Failure(BackendError.Network)
            val k = all[peer] ?: return BackendResult.Success(emptyList())
            val bundle = BundleDto(
                1,
                k.registrationId,
                k.identityKey,
                k.signedPrekey,
                k.kyberLastResort,
                k.prekeys.firstOrNull()
            )
            return BackendResult.Success(listOf(bundle))
        }

        override suspend fun selfBundles(): BackendResult<List<BundleDto>> = BackendResult.Success(emptyList())
    }

    private fun item(id: String, envelope: EnvelopeInDto?) = MessageFeedItem(
        id = id, seq = 1, contactId = "c-alice", outgoing = false, clientId = null, text = null, sourceLanguage = null,
        targetLanguage = null, replyTo = null, forwarded = false, createdAt = 1, editedAt = null, deleted = false,
        deliveredAt = null, readAt = null, reactionMine = null, reactionPeer = null, pinned = null, attachment = null,
        envelope = envelope,
    )

    /** У быстрой фразы нет открытого варианта даже при ручном повторе или правке. */
    @Test
    fun arrivalRequiresPeerKeys() = runTest {
        // Сервер ещё не видел ключей Боба.
        val all = mutableMapOf<String, KeysUploadDto>()
        val keys = Keys("alice", "bob", all)
        val alice = E2eEngine(E2eStore(Memory()), keys) { 1_000L }
        val server = FakeMessagesBackend()
        val sealed = SealedMessagesBackend(server, alice)
        val request = OutgoingMessage("k", "c-bob", "Home", null, null, false, null, arrival = true)
        keys.offline = true
        assertEquals(BackendResult.Failure(BackendError.Network), sealed.send(request))
        keys.offline = false
        assertTrue(sealed.send(request) is BackendResult.Failure)
        assertTrue(sealed.edit("m", "Home", "c-bob", requireSealed = true) is BackendResult.Failure)
        assertTrue(server.sent.isEmpty() && server.edits.isEmpty())
        // После появления ключей повтор уходит конвертом, без нового client_id.
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", "alice", all)) { 1_000L }
        assertTrue(bob.ready())
        assertTrue(sealed.send(request) is BackendResult.Success)
        // Единственная доставленная попытка.
        val sent = server.sent.single()
        assertEquals("k", sent.clientId)
        assertEquals("peer", sent.envelopes?.single()?.to)
    }

    /** Отметка и трансляция: сервер видит только конверты, получатель — карточку и последнюю точку. */
    @Test
    fun cardsTravelOnlySealed() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val alice = E2eEngine(E2eStore(Memory()), Keys("alice", "bob", all)) { 1_000L }
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", "alice", all)) { 1_000L }
        assertTrue(alice.ready() && bob.ready())
        val server = FakeMessagesBackend()
        val sealed = SealedMessagesBackend(server, alice)
        val inbox = FakeMessagesBackend()
        val reader = SealedMessagesBackend(inbox, bob)
        suspend fun read(envelope: EnvelopeOutDto): MessageFeedItem {
            inbox.pages += MessageFeedPage(listOf(item("m", EnvelopeInDto(envelope.type, envelope.body, 1))), 1, false)
            return (reader.feed(0, 10) as BackendResult.Success).value.items.single()
        }
        val mark = ArrivalMark(ArrivalKind.HOME, "Home", "2026-12-22T18:05:00+03:00")
        val home = OutgoingMessage("k1", "c-bob", "Home · 18:05", null, null, false, null, arrivalMark = mark)
        assertTrue(sealed.send(home) is BackendResult.Success)
        assertEquals(mark, read(checkNotNull(server.sent.last().envelopes).single()).arrivalMark)

        val alarm = SosMark(SosKind.ON, "11111111-2222-4333-8444-555555555555", "2026-12-23T18:05:00+03:00")
        val sos = OutgoingMessage("k3", "c-bob", "SOS · 18:05", null, null, false, null, sos = alarm)
        assertTrue(sealed.send(sos) is BackendResult.Success)
        val got = read(checkNotNull(server.sent.last().envelopes).single())
        assertEquals("SOS · 18:05" to alarm, got.text to got.sos)

        val start = ChatLocation(55.1, 37.1, 10, 100, 900)
        val live = OutgoingMessage("k2", "c-bob", "Live", null, null, false, null, location = start)
        assertTrue(sealed.send(live) is BackendResult.Success)
        assertEquals(start, read(checkNotNull(server.sent.last().envelopes).single()).location)
        val update = LocationUpdate("m", "k2", "c-bob", "Live", start.copy(latitude = 55.2, at = 130), null)
        assertTrue(sealed.updateLocation(update) is BackendResult.Success)
        val next = read(server.sealedEdits.single().second.single())
        assertEquals("Live" to 55.2, next.text to next.location?.latitude)
        assertTrue(reader.acknowledge(listOf("m"), read = false, cursor = 1) is BackendResult.Success)
    }

    @Test
    fun `лента публикует ключи устройства, которое ещё не писало (ERR-0066)`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", "alice", all)) { 1_000L }
        SealedMessagesBackend(FakeMessagesBackend(), bob).feed(0, 100)
        assertTrue(all.containsKey("bob"))
    }

    @Test
    fun `отправка шифруется, лента расшифровывается, mismatch — повтор, без ключей — открыто`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val aliceKeys = Keys("alice", "bob", all)
        val alice = E2eEngine(E2eStore(Memory()), aliceKeys) { 1_000L }
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", "alice", all)) { 1_000L }
        val aliceServer = FakeMessagesBackend()
        val sealed = SealedMessagesBackend(aliceServer, alice)

        // У Боба ещё нет ключей — открыто.
        assertTrue(alice.ready())
        sealed.send(OutgoingMessage("k1", "c-bob", "открыто", null, null, false, null))
        assertNull(aliceServer.sent.last().envelopes)

        // Боб загрузил ключи; mismatch на первую попытку (кэш устройств пуст) — повтор.
        assertTrue(bob.ready())
        alice.forgetDevices("c-bob")
        aliceServer.sendFailure = BackendError.Http(409, BackendErrorCode.DEVICES_MISMATCH, "mismatch")
        sealed.send(OutgoingMessage("k2", "c-bob", "секрет", null, null, false, null))
        assertEquals(2, aliceServer.sent.size - 1)
        assertEquals(3, aliceKeys.bundlesAsked) // первый раз — ещё без ключей Боба, затем попытка и повтор
        // Порог Ф6: e2e_required — тоже повтор с новыми связками.
        aliceServer.sendFailure = BackendError.Http(409, BackendErrorCode.E2E_REQUIRED, "required")
        val before = aliceServer.sent.size
        sealed.send(OutgoingMessage("k2r", "c-bob", "секрет", null, null, false, null))
        assertEquals(2, aliceServer.sent.size - before)
        aliceServer.sendFailure = null
        sealed.send(OutgoingMessage("k3", "c-bob", "секрет", null, null, false, null))
        val out = aliceServer.sent.last()
        val envelope = checkNotNull(out.envelopes).single()
        assertEquals("peer", envelope.to)

        // Лента Боба: конверт → текст.
        val bobServer = FakeMessagesBackend()
        bobServer.pages += MessageFeedPage(listOf(item("m1", EnvelopeInDto(envelope.type, envelope.body, 1))), 1, false)
        val page = (SealedMessagesBackend(bobServer, bob).feed(0, 50) as BackendResult.Success).value
        assertEquals("секрет", page.items.single().text)
        assertNull(page.items.single().envelope)

        // Испорченный конверт — заглушка.
        bobServer.pages += MessageFeedPage(listOf(item("m2", EnvelopeInDto("whisper", "AAAA", 1))), 2, false)
        val broken = (SealedMessagesBackend(bobServer, bob).feed(1, 50) as BackendResult.Success).value
        assertEquals(SealedMessagesBackend.unreadable(), broken.items.single().text)
        assertEquals("🔒 Couldn't decrypt this message", SealedMessagesBackend.unreadable("fr"))
    }

    @Test
    fun `вложение шифруется по частям, ключ едет в конверте, получатель расшифровывает`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val alice = E2eEngine(E2eStore(Memory()), Keys("alice", "bob", all)) { 1_000L }
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", "alice", all)) { 1_000L }
        assertTrue(bob.ready())
        val aliceKeys = AttachmentKeys(Memory())
        val server = FakeAttachmentsBackend(partBytes = 768 * 1024)
        val sealedFiles = SealedAttachmentsBackend(server, alice, aliceKeys)
        val file = ByteArray(SealedAttachmentsBackend.CHUNK * 2 + 777) { (it % 251).toByte() }
        val photo = ChatAttachment(
            kind = AttachmentKind.FILE,
            mime = "application/pdf",
            size = file.size.toLong(),
            name = "отчёт.pdf",
        )

        val slot = (sealedFiles.create(AttachmentUpload("c-bob", photo)) as BackendResult.Success).value
        val created = server.created.single()
        assertTrue(created.encrypted)
        assertEquals("application/octet-stream", created.attachment.mime)
        assertNull(created.attachment.name)
        assertEquals(file.size + 3L * 16, created.attachment.size)
        assertEquals(SealedAttachmentsBackend.CHUNK, slot.partBytes)
        file.toList().chunked(slot.partBytes).forEachIndexed { i, part ->
            sealedFiles.uploadPart(slot.id, i, part.toByteArray())
        }
        val stored = server.uploaded.toByteArray()
        assertEquals(created.attachment.size, stored.size.toLong())
        assertTrue(stored.copyOfRange(0, 64).toList() != file.copyOfRange(0, 64).toList())

        // Сообщение с вложением без подписи — всё равно в конверте, с ключом.
        val aliceServer = FakeMessagesBackend()
        val withFile = OutgoingMessage("k1", "c-bob", "", null, null, false, slot.id)
        SealedMessagesBackend(aliceServer, alice, aliceKeys).send(withFile)
        val envelope = checkNotNull(aliceServer.sent.single().envelopes).single()

        // Боб: лента отдаёт настоящие тип, имя и размер; скачивание расшифровывает.
        val bobKeys = AttachmentKeys(Memory())
        val bobServer = FakeMessagesBackend()
        val seen = ChatAttachment(
            kind = AttachmentKind.FILE,
            mime = "application/octet-stream",
            size = stored.size.toLong(),
            serverId = slot.id,
        )
        val incoming = item("m1", EnvelopeInDto(envelope.type, envelope.body, 1)).copy(attachment = seen)
        bobServer.pages += MessageFeedPage(listOf(incoming), 1, false)
        val page = SealedMessagesBackend(bobServer, bob, bobKeys).feed(0, 50) as BackendResult.Success
        val got = page.value.items.single()
        assertEquals("application/pdf", got.attachment?.mime)
        assertEquals("отчёт.pdf", got.attachment?.name)
        assertEquals(file.size.toLong(), got.attachment?.size)
        val bobFiles = FakeAttachmentsBackend().apply { files[slot.id] = stored }
        val opened = (SealedAttachmentsBackend(bobFiles, bob, bobKeys).download(slot.id) as BackendResult.Success).value
        assertTrue(opened.contentEquals(file))
        // Подменённый байт — отказ.
        bobFiles.files[slot.id] = stored.copyOf().also { it[10] = (it[10] + 1).toByte() }
        assertTrue(SealedAttachmentsBackend(bobFiles, bob, bobKeys).download(slot.id) is BackendResult.Failure)
    }

    @Test
    fun `кружок — vn едет в конверте, получатель видит квадратное видео кружком`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val alice = E2eEngine(E2eStore(Memory()), Keys("alice", "bob", all)) { 1_000L }
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", "alice", all)) { 1_000L }
        assertTrue(bob.ready())
        val aliceKeys = AttachmentKeys(Memory())
        val server = FakeAttachmentsBackend(partBytes = 768 * 1024)
        val note = ChatAttachment(
            kind = AttachmentKind.VIDEO,
            mime = "video/mp4",
            size = 1000,
            durationMs = 3000,
            width = 400,
            height = 400,
            videoNote = true,
        )
        val sealedFiles = SealedAttachmentsBackend(server, alice, aliceKeys)
        val slot = (sealedFiles.create(AttachmentUpload("c-bob", note)) as BackendResult.Success).value
        val aliceServer = FakeMessagesBackend()
        val sent = OutgoingMessage("k1", "c-bob", "", null, null, false, slot.id, videoNote = true)
        SealedMessagesBackend(aliceServer, alice, aliceKeys).send(sent)
        val envelope = checkNotNull(aliceServer.sent.single().envelopes).single()

        // Сервер видит обычное видео; квадрат — кружок.
        val seen = ChatAttachment(
            kind = AttachmentKind.VIDEO,
            mime = "application/octet-stream",
            size = 1048,
            width = 400,
            height = 400,
            serverId = slot.id,
        )
        val incoming = item("m1", EnvelopeInDto(envelope.type, envelope.body, 1)).copy(attachment = seen)
        val bobServer = FakeMessagesBackend()
        bobServer.pages += MessageFeedPage(listOf(incoming), 1, false)
        val page = SealedMessagesBackend(bobServer, bob, AttachmentKeys(Memory())).feed(0, 50)
        val got = (page as BackendResult.Success).value
        assertTrue(checkNotNull(got.items.single().attachment).videoNote)

        // Кружком показывается только квадратное видео (e2e.md § «Видеокружок»).
        val wide = ChatAttachment(kind = AttachmentKind.VIDEO, mime = "video/mp4", size = 1, width = 400, height = 300)
        val photo = wide.copy(kind = AttachmentKind.IMAGE, mime = "image/jpeg", height = 400)
        assertTrue(!wide.isSquareVideo)
        assertTrue(!photo.isSquareVideo)
    }

    @Test
    fun `свой стикер — sk едет в конверте, у JPEG признак не берётся (C-0126)`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val alice = E2eEngine(E2eStore(Memory()), Keys("alice", "bob", all)) { 1_000L }
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", "alice", all)) { 1_000L }
        assertTrue(bob.ready())
        for ((mime, expected) in listOf("image/webp" to "😎", "image/jpeg" to null)) {
            val keys = AttachmentKeys(Memory())
            val picture = ChatAttachment(AttachmentKind.IMAGE, mime, 1000, width = 512, height = 512)
                .copy(stickerEmoji = "😎")
            val files = SealedAttachmentsBackend(FakeAttachmentsBackend(partBytes = 768 * 1024), alice, keys)
            val slot = (files.create(AttachmentUpload("c-bob", picture)) as BackendResult.Success).value
            val server = FakeMessagesBackend()
            val sent = OutgoingMessage("k-$mime", "c-bob", "", null, null, false, slot.id, stickerEmoji = "😎")
            SealedMessagesBackend(server, alice, keys).send(sent)
            val envelope = checkNotNull(server.sent.single().envelopes).single()

            // Сервер видит обычное шифрованное фото.
            val seen = ChatAttachment(AttachmentKind.IMAGE, "application/octet-stream", 1048, serverId = slot.id)
            val incoming = item("m-$mime", EnvelopeInDto(envelope.type, envelope.body, 1)).copy(attachment = seen)
            val bobServer = FakeMessagesBackend()
            bobServer.pages += MessageFeedPage(listOf(incoming), 1, false)
            val page = SealedMessagesBackend(bobServer, bob, AttachmentKeys(Memory())).feed(0, 50)
            val got = (page as BackendResult.Success).value.items.single()
            assertEquals(expected, got.attachment?.stickerEmoji)
            assertEquals(mime, got.attachment?.mime)
        }
    }

    @Test
    fun `стикер — st едет в конверте, текст — эмодзи, кривой st остаётся текстом (C-0072)`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val alice = E2eEngine(E2eStore(Memory()), Keys("alice", "bob", all)) { 1_000L }
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", "alice", all)) { 1_000L }
        assertTrue(bob.ready())
        val sticker = ChatSticker("inly", "hello", "👋")
        val aliceServer = FakeMessagesBackend()
        val sent = OutgoingMessage("k1", "c-bob", "👋", null, null, false, null, sticker = sticker)
        SealedMessagesBackend(aliceServer, alice, AttachmentKeys(Memory())).send(sent)
        val request = aliceServer.sent.single()
        val envelope = checkNotNull(request.envelopes).single()

        val bobServer = FakeMessagesBackend()
        bobServer.pages += MessageFeedPage(listOf(item("m1", EnvelopeInDto(envelope.type, envelope.body, 1))), 1, false)
        val page = SealedMessagesBackend(bobServer, bob, AttachmentKeys(Memory())).feed(0, 50) as BackendResult.Success
        val got = page.value.items.single()
        assertEquals(sticker, got.sticker)
        assertEquals("👋", got.text)

        // Кривой id набора — стикера нет, сообщение остаётся эмодзи-текстом.
        assertNull(StickerDto("Bad Pack", "hello", "👋").model())
        assertNull(StickerDto("inly", "hello", "").model())
    }

    @Test
    fun `исчезающие — dt и svc едут в конверте, неизвестный svc пропускается (C-0068)`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val alice = E2eEngine(E2eStore(Memory()), Keys("alice", "bob", all)) { 1_000L }
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", "alice", all)) { 1_000L }
        assertTrue(bob.ready())
        val aliceServer = FakeMessagesBackend()
        val sealed = SealedMessagesBackend(aliceServer, alice)
        sealed.send(OutgoingMessage("k1", "c-bob", "пока", null, null, false, null, disappearS = DAY))
        sealed.send(OutgoingMessage("k2", "c-bob", "", null, null, false, null, disappearSet = WEEK))
        val (text, timer) = aliceServer.sent.map { checkNotNull(it.envelopes).single() }

        val bobServer = FakeMessagesBackend()
        val first = item("m1", EnvelopeInDto(text.type, text.body, 1)).copy(createdAt = 100)
        val second = item("m2", EnvelopeInDto(timer.type, timer.body, 1)).copy(createdAt = 101)
        bobServer.pages += MessageFeedPage(listOf(first, second), 2, false)
        val got = (SealedMessagesBackend(bobServer, bob).feed(0, 50) as BackendResult.Success).value.items
        assertEquals(DAY, got[0].disappearS)
        assertEquals(100L + DAY, got[0].expiresAt)
        assertEquals(WEEK, got[1].disappearSet)
        assertNull(got[1].text)

        // Неизвестный svc — запись помечена «мимо ленты».
        val future = (alice.seal("c-bob", "{\"v\":1,\"svc\":\"future\"}".toByteArray()) as SealOutcome.Sealed)
        val envelope = future.envelopes.single()
        bobServer.pages += MessageFeedPage(listOf(item("m3", EnvelopeInDto(envelope.type, envelope.body, 1))), 3, false)
        val third = (SealedMessagesBackend(bobServer, bob).feed(2, 50) as BackendResult.Success).value.items.single()
        assertTrue(third.skipped)
    }

    private companion object {
        const val LOTS = 100
        const val DAY = 86_400
        const val WEEK = 604_800
    }
}
