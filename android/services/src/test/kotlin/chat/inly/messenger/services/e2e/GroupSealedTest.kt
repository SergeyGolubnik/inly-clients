/*
 * GroupSealedTest.kt
 * Inly Android · Services · Тесты · Группы
 *
 * Что проверяет (C-0051, ADR-071): сообщение группы шифруется каждому участнику (`to: member` с member_id):
 * контакту — по сеансу личного чата, не контакту — по адресу `g:<группа>:<участник>` со связками участника;
 * получатели расшифровывают по sender_member_id, имя отправителя приходит в содержимом; конверт из чужой группы
 * не принимается; лента сервера с group_id превращается в ключ чата `g:<id>`; каталог групп переживает
 * перезапуск снимком и убирает группу на 404.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.ChatPoll
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.models.messages.PollAction
import chat.inly.messenger.models.messages.PollBallot
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.EnvelopeInDto
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto
import chat.inly.messenger.services.backend.dto.FeedResponseDto
import chat.inly.messenger.services.channels.ChannelKeyChannel
import chat.inly.messenger.services.groupcall.GroupCallKey
import chat.inly.messenger.services.groupcall.GroupCallKeyChannel
import chat.inly.messenger.services.groupcall.GroupCallKeyRing
import chat.inly.messenger.services.groups.GroupDirectory
import chat.inly.messenger.services.groups.GroupDto
import chat.inly.messenger.services.groups.GroupMemberDto
import chat.inly.messenger.services.groups.GroupViewDto
import chat.inly.messenger.services.messages.FakeMessagesBackend
import chat.inly.messenger.services.messages.MessageFeedItem
import chat.inly.messenger.services.messages.MessageFeedPage
import chat.inly.messenger.services.messages.OutgoingMessage
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Единая группа для конвертов в этом наборе проверок. */
private const val GROUP = "11111111-1111-1111-1111-111111111111"

/** Проверки групповых конвертов. */
class GroupSealedTest {
    /** Группа глазами участника [myId]; [contactOf] — member_id → моя строка контакта. */
    private fun view(myId: String, contactOf: Map<String, String>) = GroupViewDto(
        group = GroupDto(id = GROUP, title = "Семья", myRole = roleOf(myId), myMemberId = myId),
        members = listOf(ALICE_M, BOB_M, VERA_M).map { m ->
            GroupMemberDto(
                memberId = m,
                role = roleOf(m),
                contactId = contactOf[m],
                me = m == myId,
                devices = listOf(1),
            )
        },
    )

    private fun roleOf(memberId: String) = if (memberId == ALICE_M) "owner" else "member"

    @Test
    fun `группа — конверт каждому участнику, контакту и не контакту, получатели расшифровывают с именем`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        // Аня: Боря — контакт c-bob, Вера — не контакт (только member_id).
        val aliceKeys = Keys("alice", all, contacts = mapOf("c-bob" to "bob"), members = mapOf(VERA_M to "vera"))
        val alice = E2eEngine(E2eStore(Memory()), aliceKeys) { 1_000L }
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", all, contacts = mapOf("c-alice" to "alice"))) { 1_000L }
        val vera = E2eEngine(E2eStore(Memory()), Keys("vera", all, members = mapOf(ALICE_M to "alice"))) { 1_000L }
        for (e in listOf(alice, bob, vera)) assertTrue(e.ready())

        val aliceDir = GroupDirectory(Groups { view(ALICE_M, mapOf(BOB_M to "c-bob")) }, alice, null)
        val aliceServer = FakeMessagesBackend()
        val sealed = SealedMessagesBackend(aliceServer, alice, groups = aliceDir, myName = { "Аня" })
        sealed.send(OutgoingMessage("k1", GroupChat.key(GROUP), "всем привет", null, null, false, null))
        val envelopes = checkNotNull(aliceServer.sent.last().envelopes)
        assertEquals(setOf(BOB_M, VERA_M), envelopes.map { it.memberId }.toSet())
        assertTrue(envelopes.all { it.to == "member" && it.type == "prekey" })
        assertEquals(listOf("$GROUP/$VERA_M"), aliceKeys.memberAsks) // не контакту — связки участника группы

        // Боря: Аня — его контакт; Вера: Аня — только участник.
        val bobDir = GroupDirectory(Groups { view(BOB_M, mapOf(ALICE_M to "c-alice")) }, bob, null)
        val bobServer = FakeMessagesBackend()
        val toBob = envelopes.first { it.memberId == BOB_M }
        bobServer.pages += MessageFeedPage(listOf(item("m1", ALICE_M, toBob)), 1, false)
        val atBob = opened(bobServer, bob, bobDir)
        assertEquals("всем привет", atBob.text)
        assertEquals("Аня", atBob.senderName)

        val veraDir = GroupDirectory(Groups { view(VERA_M, emptyMap()) }, vera, null)
        val veraServer = FakeMessagesBackend()
        val toVera = envelopes.first { it.memberId == VERA_M }
        veraServer.pages += MessageFeedPage(listOf(item("m1", ALICE_M, toVera)), 1, false)
        val atVera = opened(veraServer, vera, veraDir)
        assertEquals("всем привет", atVera.text)

        // Тот же конверт, выданный за сообщение другой группы, — не наш: заглушка.
        val otherKey = GroupChat.key("99999999-9999-9999-9999-999999999999")
        val forged = item("m2", ALICE_M, toBob).copy(contactId = otherKey)
        val otherDir = GroupDirectory(Groups { view(BOB_M, mapOf(ALICE_M to "c-alice")) }, bob, null)
        bobServer.pages += MessageFeedPage(listOf(forged), 2, false)
        val rejected = opened(bobServer, bob, otherDir, since = 1)
        assertEquals(SealedMessagesBackend.unreadable(), rejected.text)

        // Тем же сеансом передаём тихое изменение. В другой группе оно не должно дать даже заглушки.
        checkGroupData(sealed, aliceServer, GROUP, BOB_M, otherKey) { envelope, key, since ->
            val row = item("data$since", ALICE_M, envelope).copy(contactId = key)
            bobServer.pages += MessageFeedPage(listOf(row), since + 1, false)
            opened(bobServer, bob, bobDir, since)
        }
    }

    @Test
    fun `упоминания (C-0052) — в шифрованном содержимом, получатель видит годные`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val alice = E2eEngine(E2eStore(Memory()), Keys("alice", all, contacts = mapOf("c-bob" to "bob"))) { 1_000L }
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", all, contacts = mapOf("c-alice" to "alice"))) { 1_000L }
        for (e in listOf(alice, bob)) assertTrue(e.ready())
        val aliceDir = GroupDirectory(Groups { view(ALICE_M, mapOf(BOB_M to "c-bob")) }, alice, null)
        val aliceServer = FakeMessagesBackend()
        // В этой группе у Веры нет ключей. Быстрая фраза не должна уйти одному Боре.
        val arrival = OutgoingMessage("a1", GroupChat.key(GROUP), "Home", null, null, false, null, arrival = true)
        val sender = SealedMessagesBackend(aliceServer, alice, groups = aliceDir)
        assertTrue(sender.send(arrival) is BackendResult.Failure)
        assertTrue(aliceServer.sent.isEmpty())
        // Проверка упоминания остаётся доступна для обычного сообщения.
        val text = "@Боря, смотри"
        // Второй отрезок — не с «@»: отбросится у получателя.
        val marks = listOf(ChatMention(BOB_M, 0, 5), ChatMention(VERA_M, 7, 3))
        SealedMessagesBackend(aliceServer, alice, groups = aliceDir)
            .send(OutgoingMessage("k1", GroupChat.key(GROUP), text, null, null, false, null, mentions = marks))
        val toBob = checkNotNull(aliceServer.sent.last().envelopes).first { it.memberId == BOB_M }

        val bobDir = GroupDirectory(Groups { view(BOB_M, mapOf(ALICE_M to "c-alice")) }, bob, null)
        val bobServer = FakeMessagesBackend()
        bobServer.pages += MessageFeedPage(listOf(item("m1", ALICE_M, toBob)), 1, false)
        val atBob = opened(bobServer, bob, bobDir)
        assertEquals(text, atBob.text)
        assertEquals(listOf(ChatMention(BOB_M, 0, 5)), atBob.mentions)
    }

    @Test
    fun `опрос (C-0070) — poll в содержимом, голос и закрытие — сервисные silent мимо ленты`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val alice = E2eEngine(E2eStore(Memory()), Keys("alice", all, contacts = mapOf("c-bob" to "bob"))) { 1_000L }
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", all, contacts = mapOf("c-alice" to "alice"))) { 1_000L }
        for (e in listOf(alice, bob)) assertTrue(e.ready())
        val aliceDir = GroupDirectory(Groups { view(ALICE_M, mapOf(BOB_M to "c-bob")) }, alice, null)
        val aliceServer = FakeMessagesBackend()
        val sealed = SealedMessagesBackend(aliceServer, alice, groups = aliceDir)
        val chat = GroupChat.key(GROUP)
        val poll = ChatPoll("Куда?", listOf("Море", "Горы"), multi = true, anon = true)
        sealed.send(OutgoingMessage("k1", chat, "📊 Куда?", null, null, false, null, poll = poll))
        sealed.send(OutgoingMessage("k2", chat, "", null, null, false, null, pollId = "P1", choices = listOf(0, 1)))
        sealed.send(OutgoingMessage("k3", chat, "", null, null, false, null, pollId = "p1"))
        assertTrue(aliceServer.sent.drop(1).all { it.silent && it.envelopes != null })
        val toBob = aliceServer.sent.map { m -> checkNotNull(m.envelopes).first { it.memberId == BOB_M } }

        val bobDir = GroupDirectory(Groups { view(BOB_M, mapOf(ALICE_M to "c-alice")) }, bob, null)
        val bobServer = FakeMessagesBackend()
        bobServer.pages += MessageFeedPage(toBob.mapIndexed { i, e -> item("m$i", ALICE_M, e) }, 3, false)
        val bobSealed = SealedMessagesBackend(bobServer, bob, groups = bobDir)
        val got = (bobSealed.feed(0, 50) as BackendResult.Success).value.items
        assertEquals(poll, got[0].poll)
        assertEquals("📊 Куда?", got[0].text)
        val ballot = PollBallot(listOf(0, 1), got[1].createdAt, got[1].seq)
        assertEquals(PollAction("p1", ALICE_M, ballot), got[1].pollAction)
        assertTrue(got[1].skipped)
        assertEquals(PollAction("p1", ALICE_M, null), got[2].pollAction)
    }

    @Test
    fun `превью ссылки (C-0053) — в содержимом, без вложения картинки нет, без ссылки в тексте превью нет`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val alice = E2eEngine(E2eStore(Memory()), Keys("alice", all, contacts = mapOf("c-bob" to "bob"))) { 1_000L }
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", all, contacts = mapOf("c-alice" to "alice"))) { 1_000L }
        for (e in listOf(alice, bob)) assertTrue(e.ready())
        val aliceDir = GroupDirectory(Groups { view(ALICE_M, mapOf(BOB_M to "c-bob")) }, alice, null)
        val aliceServer = FakeMessagesBackend()
        val text = "смотри https://example.org/a"
        val preview = LinkPreview(
            url = "https://example.org/a",
            title = "Заголовок",
            description = "Описание",
            site = "Example",
            image = true,
        )
        val sealed = SealedMessagesBackend(aliceServer, alice, groups = aliceDir)
        val chat = GroupChat.key(GROUP)
        sealed.send(OutgoingMessage("k1", chat, text, null, null, false, null, linkPreview = preview))
        sealed.send(OutgoingMessage("k2", chat, "без ссылки", null, null, false, null, linkPreview = preview))
        val first = checkNotNull(aliceServer.sent[0].envelopes).first { it.memberId == BOB_M }
        val second = checkNotNull(aliceServer.sent[1].envelopes).first { it.memberId == BOB_M }

        val bobDir = GroupDirectory(Groups { view(BOB_M, mapOf(ALICE_M to "c-alice")) }, bob, null)
        val bobServer = FakeMessagesBackend()
        bobServer.pages += MessageFeedPage(listOf(item("m1", ALICE_M, first)), 1, false)
        assertEquals(preview.copy(image = false), opened(bobServer, bob, bobDir).linkPreview)
        bobServer.pages += MessageFeedPage(listOf(item("m2", ALICE_M, second)), 2, false)
        assertNull(opened(bobServer, bob, bobDir, since = 1).linkPreview)
    }

    @Test
    fun `лента — group_id становится ключом чата, реакции участников и отправитель`() {
        val json = """{"messages":[{"id":"M1","seq":5,"contact_id":null,"group_id":"$GROUP",
            "sender_member_id":"$ALICE_M","direction":"in",
            "reactions":{"mine":null,"peer":null,"members":{"$BOB_M":"👍"}},
            "envelope":{"type":"whisper","body":"AAAA","sender_device_no":1}}]}"""
        val page = BackendJson.format.decodeFromString(FeedResponseDto.serializer(), json)
        val item = page.messages.single().toItem(now = 1)
        assertEquals(GroupChat.key(GROUP), item.contactId)
        assertEquals(ALICE_M, item.senderMemberId)
        assertEquals(mapOf(BOB_M to "👍"), item.memberReactions)
        assertEquals(GROUP, GroupChat.groupId(item.contactId))
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun `ключ кадров звонка (C-0071) — адресно и тихо, у получателя мимо ленты`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val alice = E2eEngine(E2eStore(Memory()), Keys("alice", all, contacts = mapOf("c-bob" to "bob"))) { 1_000L }
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", all, contacts = mapOf("c-alice" to "alice"))) { 1_000L }
        for (e in listOf(alice, bob)) assertTrue(e.ready())
        val aliceDir = GroupDirectory(Groups { view(ALICE_M, mapOf(BOB_M to "c-bob")) }, alice, null)
        val aliceServer = FakeMessagesBackend()
        val aliceKeys = GroupCallKeyChannel()
        SealedMessagesBackend(aliceServer, alice, groups = aliceDir, callKeys = aliceKeys)
        val key = GroupCallKey(GROUP, CALL, ALICE_M, "$ALICE_M:1", ByteArray(32) { it.toByte() }, 3)
        assertTrue(aliceKeys.send(key, listOf(BOB_M)))
        val sent = aliceServer.sent.single()
        assertEquals(listOf(BOB_M), sent.only)
        assertTrue(sent.silent)
        val envelopes = checkNotNull(sent.envelopes)
        assertEquals(listOf(BOB_M), envelopes.map { it.memberId }) // ни Вере, ни себе

        val bobDir = GroupDirectory(Groups { view(BOB_M, mapOf(ALICE_M to "c-alice")) }, bob, null)
        val bobServer = FakeMessagesBackend()
        val bobKeys = GroupCallKeyChannel()
        val got = mutableListOf<GroupCallKey>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { bobKeys.incoming.collect { got += it } }
        bobServer.pages += MessageFeedPage(listOf(item("m1", ALICE_M, envelopes.single())), 1, false)
        val bobSealed = SealedMessagesBackend(bobServer, bob, groups = bobDir, callKeys = bobKeys)
        val atBob = (bobSealed.feed(0, 50) as BackendResult.Success).value.items.single()
        assertTrue(atBob.skipped)
        assertNull(atBob.text)
        assertEquals(listOf(key), got)

        // identity не того, кто прислал конверт, — ключ не принимается.
        val forged = key.copy(identity = "$VERA_M:1")
        aliceServer.sent.clear()
        aliceKeys.send(forged, listOf(BOB_M))
        val forgedEnvelope = checkNotNull(aliceServer.sent.single().envelopes).single()
        bobServer.pages += MessageFeedPage(listOf(item("m2", ALICE_M, forgedEnvelope)), 2, false)
        bobSealed.feed(1, 50)
        assertEquals(1, got.size)
    }

    /** Смена ключа аккаунта между двумя входами в звонок, реальное шифрование конвертов libsignal. */
    @Test
    fun `после замены телефона ключ звонка открывается только на новом устройстве без контакта`() = runTest {
        // Общий каталог открытых ключей.
        val all = mutableMapOf<String, KeysUploadDto>()
        // Алиса знает только member_id Бори.
        val directory = Keys("alice", all, members = mapOf(BOB_M to "bob"))
        // Отправитель со сквозным кэшем на оба входа.
        val alice = E2eEngine(E2eStore(Memory()), directory) { 1_000L }
        fun phone() = E2eEngine(E2eStore(Memory()), Keys("bob", all)) { 1_000L }
        // Первый телефон Бори.
        val old = phone()
        assertTrue(alice.ready())
        assertTrue(old.ready())
        // В группе участники без контактных адресов.
        val group = GroupDirectory(Groups { view(ALICE_M, emptyMap()) }, alice, null)
        // Транспорт запоминает исходящие конверты.
        val server = FakeMessagesBackend()
        // Тот же путь отправки, что у менеджера звонка.
        val keys = GroupCallKeyChannel()
        SealedMessagesBackend(server, alice, groups = group, callKeys = keys)
        // Первый ключ кадров.
        val key = GroupCallKey(GROUP, CALL, ALICE_M, "$ALICE_M:1", ByteArray(32) { 1 }, 0)
        // У Бори адрес Алисы тоже групповой.
        val sender = GroupRecipient(ALICE_M, null).address(GROUP)
        suspend fun deliver(value: GroupCallKey): EnvelopeInDto {
            assertTrue(keys.send(value, listOf(BOB_M)))
            // При смене телефона у аккаунта остаётся номер libsignal 1.
            val sent = checkNotNull(server.sent.last().envelopes).single()
            assertEquals(1, sent.deviceNo)
            return EnvelopeInDto(sent.type, sent.body, 1)
        }
        assertTrue(old.open(sender, false, deliver(key)) != null)
        // Ротация для оставшегося участника не тратит ещё одну связку.
        assertTrue(keys.send(key.copy(index = 1), listOf(BOB_M), newcomers = emptySet()))
        assertEquals(1, directory.memberAsks.size)
        // Проверим отказ при чужой подписи, когда старый сеанс ещё доступен.
        val previous = all.getValue("bob")
        // Кадр keys_changed без контакта не придёт.
        val fresh = phone()
        assertTrue(fresh.ready())
        // Новый ключ после выхода старого телефона.
        val next = key.copy(key = ByteArray(32) { 2 }, index = 2)
        // Невалидная связка не должна приводить к повторному использованию старого сеанса.
        val current = all.getValue("bob")
        all["bob"] = current.copy(signedPrekey = previous.signedPrekey)
        assertTrue(!keys.send(next, listOf(BOB_M)))
        assertTrue(!keys.send(next, listOf(BOB_M), newcomers = emptySet()))
        assertEquals(2, server.sent.size)
        all["bob"] = current
        // Одна и та же копия зашифрованного сообщения у двух телефонов.
        val envelope = deliver(next)
        assertTrue(old.open(sender, false, envelope) == null)
        // Новый телефон открывает его без ручного сброса кэша.
        val plain = checkNotNull(fresh.open(sender, false, envelope))
        // Получен именно новый ключ.
        val content = BackendJson.format.decodeFromString(E2eContent.serializer(), plain.decodeToString())
        assertTrue(GroupCallKeyRing.material(next) == content.k)
        assertEquals(List(4) { "$GROUP/$BOB_M" }, directory.memberAsks)
    }

    @Test
    fun `ключи эпох канала (C-0073) — адресно и тихо, принимаются только от автора`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val alice = E2eEngine(E2eStore(Memory()), Keys("alice", all, contacts = mapOf("c-bob" to "bob"))) { 1_000L }
        val bob = E2eEngine(E2eStore(Memory()), Keys("bob", all, contacts = mapOf("c-alice" to "alice"))) { 1_000L }
        val vera = E2eEngine(E2eStore(Memory()), Keys("vera", all, members = mapOf(BOB_M to "bob"))) { 1_000L }
        for (e in listOf(alice, bob, vera)) assertTrue(e.ready())
        val aliceDir = GroupDirectory(Groups { channelView(ALICE_M, mapOf(BOB_M to "c-bob")) }, alice, null)
        val aliceServer = FakeMessagesBackend()
        val aliceKeys = ChannelKeyChannel(Memory())
        SealedMessagesBackend(aliceServer, alice, groups = aliceDir, channelKeys = aliceKeys)
        val k1 = ByteArray(32) { 1 }
        val k2 = ByteArray(32) { 2 }
        assertTrue(aliceKeys.send(GROUP, mapOf(1 to k1, 2 to k2), listOf(BOB_M, ALICE_M)))
        val sent = aliceServer.sent.single()
        // Своё единственное устройство себе не шлёт; Боре — тихо и адресно.
        assertEquals(listOf(BOB_M), sent.only)
        assertTrue(sent.silent)
        val envelope = checkNotNull(sent.envelopes).single()
        assertEquals(BOB_M, envelope.memberId)

        val bobDir = GroupDirectory(Groups { channelView(BOB_M, mapOf(ALICE_M to "c-alice")) }, bob, null)
        val bobServer = FakeMessagesBackend()
        val bobKeys = ChannelKeyChannel(Memory())
        bobServer.pages += MessageFeedPage(listOf(item("m1", ALICE_M, envelope)), 1, false)
        val bobSealed = SealedMessagesBackend(bobServer, bob, groups = bobDir, channelKeys = bobKeys)
        val atBob = (bobSealed.feed(0, 50) as BackendResult.Success).value.items.single()
        assertTrue(atBob.skipped)
        assertNull(atBob.text)
        assertEquals(listOf(1, 2), bobKeys.store.keys(GROUP).keys.sorted())
        assertTrue(bobKeys.store.key(GROUP, 2)!!.contentEquals(k2))

        // Подписчица Вера — не автор: её «ключ» Боря не берёт.
        val veraDir = GroupDirectory(Groups { channelView(VERA_M, emptyMap()) }, vera, null)
        val veraServer = FakeMessagesBackend()
        val veraKeys = ChannelKeyChannel(Memory())
        SealedMessagesBackend(veraServer, vera, groups = veraDir, channelKeys = veraKeys)
        assertTrue(veraKeys.send(GROUP, mapOf(3 to ByteArray(32) { 3 }), listOf(BOB_M)))
        val forged = checkNotNull(veraServer.sent.single().envelopes).single()
        bobServer.pages += MessageFeedPage(listOf(item("m2", VERA_M, forged)), 2, false)
        bobSealed.feed(1, 50)
        assertNull(bobKeys.store.key(GROUP, 3))
    }

    /** Канал глазами [myId]: Аня — владелец, Боря и Вера — подписчики. */
    private fun channelView(myId: String, contactOf: Map<String, String>) = GroupViewDto(
        group = GroupDto(
            id = GROUP,
            title = "Новости",
            myRole = channelRoleOf(myId),
            myMemberId = myId,
            kind = "channel",
            channelEp = 2,
        ),
        members = listOf(ALICE_M, BOB_M, VERA_M).map { m ->
            GroupMemberDto(m, channelRoleOf(m), contactOf[m], m == myId, devices = listOf(1))
        },
    )

    private fun channelRoleOf(memberId: String) = if (memberId == ALICE_M) "owner" else "subscriber"

    @Test
    fun `каталог — снимок переживает перезапуск, 404 убирает группу`() = runTest {
        var current: GroupViewDto? = view(BOB_M, mapOf(ALICE_M to "c-alice"))
        // Читается новым экземпляром каталога без обращения к сети.
        val disk = MemoryGroupSnapshot()
        val dir = GroupDirectory(Groups { current }, null, disk)
        dir.refresh()
        assertEquals("Семья", dir.groups.value.single().group.title)
        val restarted = GroupDirectory(Groups { null }, null, disk)
        assertEquals(3, restarted.groups.value.single().members.size)
        assertEquals("c-alice", restarted.groups.value.single().member(ALICE_M)?.contactId)
        current = null
        dir.refresh(GROUP)
        assertTrue(dir.groups.value.isEmpty())
        assertNull(dir.recipients(GROUP))
    }

    private companion object {
        const val ALICE_M = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
        const val BOB_M = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
        const val VERA_M = "cccccccc-cccc-cccc-cccc-cccccccccccc"
        const val CALL = "dddddddd-dddd-dddd-dddd-dddddddddddd"
    }
}

/** Операция передаётся только в конверте своей группы. */
private suspend fun checkShopping(
    sealed: SealedMessagesBackend,
    server: FakeMessagesBackend,
    group: String,
    member: String,
    otherKey: String,
    open: suspend (EnvelopeOutDto, String) -> MessageFeedItem,
) {
    // Запрос без открытого текста.
    val change = chat.inly.messenger.models.messages.ShoppingChange.add("Milk")
    val request = OutgoingMessage("k2", GroupChat.key(group), "", null, null, false, null, shop = change)
    assertTrue(sealed.send(request) is BackendResult.Success)
    // Эмуляция доставки конверта выбранному адресату.
    val sent = server.sent.last()
    assertTrue(sent.silent && sent.text.isEmpty())
    // Только адресат может открыть свою копию.
    val envelope = checkNotNull(sent.envelopes).single { it.memberId == member }
    // Настоящий адрес группы.
    val result = open(envelope, request.contactId)
    assertEquals(change, result.shop)
    assertNull(result.text)
    // Перенос конверта в другую группу не создаёт строку.
    val wrong = open(envelope, otherKey)
    assertNull(wrong.shop)
    assertTrue(wrong.skipped)
}

/** Событие группы тоже видно только адресату внутри своей группы. */
private suspend fun checkCalendar(
    sealed: SealedMessagesBackend,
    server: FakeMessagesBackend,
    group: String,
    member: String,
    otherKey: String,
    open: suspend (EnvelopeOutDto, String) -> MessageFeedItem,
) {
    // День рождения без года: в конверте нет ни времени, ни пояса.
    val date = chat.inly.messenger.models.calendar.BirthDate(2, 29)
    val change = chat.inly.messenger.models.calendar.CalendarChange.birthday("Аня", date)
    val request = OutgoingMessage("k3", GroupChat.key(group), "", null, null, false, null, cal = change)
    assertTrue(sealed.send(request) is BackendResult.Success)
    // Серверу достаются только конверты и признак тихой доставки.
    val sent = server.sent.last()
    assertTrue(sent.silent && sent.text.isEmpty())
    // Адресат открывает свою копию.
    val envelope = checkNotNull(sent.envelopes).single { it.memberId == member }
    val result = open(envelope, request.contactId)
    assertEquals(change, result.cal)
    assertNull(result.text)
    assertTrue(!result.skipped)
    // Перенос конверта в другую группу не создаёт строку.
    val wrong = open(envelope, otherKey)
    assertNull(wrong.cal)
    assertTrue(wrong.skipped)
}

/** Покупки, календарь и альбомы по очереди; последний параметр [open] — курсор ленты. */
private suspend fun checkGroupData(
    sealed: SealedMessagesBackend,
    server: FakeMessagesBackend,
    group: String,
    member: String,
    otherKey: String,
    open: suspend (EnvelopeOutDto, String, Long) -> MessageFeedItem,
) {
    checkShopping(sealed, server, group, member, otherKey) { envelope, key -> open(envelope, key, 2) }
    checkCalendar(sealed, server, group, member, otherKey) { envelope, key -> open(envelope, key, 3) }
    checkAlbum(sealed, server, group, member, otherKey) { envelope, key -> open(envelope, key, 4) }
}

/** Альбом доходит адресату; копия без ключа файла не уходит и чужая группа не принимается. */
private suspend fun checkAlbum(
    sealed: SealedMessagesBackend,
    server: FakeMessagesBackend,
    group: String,
    member: String,
    otherKey: String,
    open: suspend (EnvelopeOutDto, String) -> MessageFeedItem,
) {
    // Название видно только внутри конверта.
    val change = chat.inly.messenger.models.albums.AlbumChange.create("Дача")
    val request = OutgoingMessage("k4", GroupChat.key(group), "", null, null, false, null, alb = change)
    assertTrue(sealed.send(request) is BackendResult.Success)
    val sent = server.sent.last()
    assertTrue(sent.silent && sent.text.isEmpty())
    val envelope = checkNotNull(sent.envelopes).single { it.memberId == member }
    assertEquals(change, open(envelope, request.contactId).alb)
    assertTrue(open(envelope, otherKey).let { it.alb == null && it.skipped })
    // Копия обещает файл, но ключа нет.
    val copy = change.copy(rev = 2, name = null, copy = change.id, at = 1)
    assertTrue(sealed.send(request.copy(clientId = "k5", alb = copy)) is BackendResult.Failure)
    assertEquals("k4", server.sent.last().clientId)
}

/** Первая страница ленты [server] через обёртку с каталогом [dir]: единственная запись. */
private suspend fun opened(server: FakeMessagesBackend, engine: E2eEngine, dir: GroupDirectory, since: Long = 0) =
    (SealedMessagesBackend(server, engine, groups = dir).feed(since, 50) as BackendResult.Success)
        .value.items.single()

/** Одна входящая запись с конвертом участника. */
private fun item(id: String, sender: String, envelope: EnvelopeOutDto) = MessageFeedItem(
    id = id, seq = 1, contactId = GroupChat.key(GROUP), outgoing = false, clientId = null, text = null,
    sourceLanguage = null, targetLanguage = null, replyTo = null, forwarded = false, createdAt = 1, editedAt = null,
    deleted = false, deliveredAt = null, readAt = null, reactionMine = null, reactionPeer = null, pinned = null,
    attachment = null, envelope = EnvelopeInDto(envelope.type, envelope.body, 1), senderMemberId = sender,
)
