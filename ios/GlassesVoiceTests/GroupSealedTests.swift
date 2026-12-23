//
//  GroupSealedTests.swift
//  Inly · Тесты · Группы
//
//  Что делает: сообщение группы шифруется каждому участнику (`to: member` с member_id): контакту — по сеансу личного
//  чата, не контакту — по адресу `g:<группа>:<участник>` со связками участника; получатели расшифровывают по
//  sender_member_id, имя — из содержимого; конверт из чужой группы не принимается; лента с group_id — ключ `g:<id>`;
//  отправка уходит с group_id; каталог переживает перезапуск снимком и убирает группу на group_not_found; ключ кадров
//  звонка (`call_key`, C-0071) — адресно и мимо ленты.
//  Зачем: C-0051, ADR-071 — шифрование групп проверяется без сети; поведение — как GroupSealedTest.kt на Android.
//  Связи: E2eEngine, GroupRecipient, SealedMessagesBackend, GroupsService, MessageFeedItem; фейки ниже и E2eEngineTests.
//

import XCTest
@testable import GlassesVoice

/// Группы: шифрование, лента, каталог.
@MainActor
final class GroupSealedTests: XCTestCase {
    /// Группа теста.
    private let group = "11111111-1111-1111-1111-111111111111"
    /// Аня — владелец.
    private let aliceM = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
    /// Боря — контакт Ани.
    private let bobM = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
    /// Вера — не контакт Ани.
    private let veraM = "cccccccc-cccc-cccc-cccc-cccccccccccc"

    /// Устройство учётной записи с номером 1: связки контактов и участников — по таблицам на общем сервере ключей.
    final class Member: E2eKeysBackend {
        /// Сервер ключей.
        let server: E2eEngineTests.KeyServer
        /// Учётная запись.
        let account: String
        /// contact_id → учётная запись.
        var contacts: [String: String] = [:]
        /// member_id → учётная запись.
        var members: [String: String] = [:]
        /// Запросы связок участников «группа/участник».
        var memberAsks: [String] = []
        /// Хранилище.
        let memory = E2eEngineTests.Memory()
        /// Движок.
        lazy var engine = E2eEngine(store: E2eStore(secure: memory), backend: self, now: { Date(timeIntervalSince1970: 1_000_000) })

        /// Запоминает сервер и учётную запись.
        init(_ server: E2eEngineTests.KeyServer, _ account: String) {
            self.server = server
            self.account = account
        }

        /// Загрузка ключей устройства 1.
        func putKeys(_ keys: E2eKeysUpload) async throws {
            server.keys["\(account):1"] = keys
            server.prekeys["\(account):1", default: []] += keys.prekeys
            server.kyber["\(account):1", default: []] += keys.kyberPrekeys
        }

        /// Пополнение — не нужно тесту.
        func addPrekeys(prekeys: [E2ePrekey], kyber: [E2eSignedKey]) async throws {}

        /// Остаток одноразовых.
        func count() async throws -> (prekeys: Int, kyber: Int) {
            (server.prekeys["\(account):1"]?.count ?? 0, server.kyber["\(account):1"]?.count ?? 0)
        }

        /// Связки контакта по таблице.
        func contactBundles(contactID: String) async throws -> [E2eBundle] {
            contacts[contactID].map { server.take($0) } ?? []
        }

        /// Своих других устройств нет.
        func selfBundles() async throws -> [E2eBundle] { [] }

        /// Связки участника группы по таблице; запрос запоминается.
        func memberBundles(groupID: String, memberID: String) async throws -> [E2eBundle] {
            memberAsks.append("\(groupID)/\(memberID)")
            return members[memberID].map { server.take($0) } ?? []
        }
    }

    /// Сервер групп: одна группа глазами `view`; nil — меня в ней нет.
    final class Groups: GroupsBackend {
        /// Что вернуть на GET группы.
        var view: GroupEntry?

        /// Группа или group_not_found.
        func get(_ id: String) async throws -> GroupEntry {
            guard let view, view.group.id == id else { throw GroupFailure.notFound }
            return view
        }

        /// id групп.
        func list() async throws -> [String] { view.map { [$0.group.id] } ?? [] }

        /// Прочие маршруты — пустой ответ.
        func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] { [:] }
    }

    /// Группа глазами участника `me`; `contactOf` — member_id → моя строка контакта.
    private func view(_ me: String, _ contactOf: [String: String]) -> GroupEntry {
        GroupEntry(
            group: ChatGroup(id: group, title: "Семья", photoVersion: nil, myRole: me == aliceM ? .owner : .member, myMemberID: me,
                             joinApproval: true, muted: false, memberCount: 3, createdAt: Date(timeIntervalSince1970: 1)),
            members: [aliceM, bobM, veraM].map {
                GroupMember(memberID: $0, role: $0 == aliceM ? .owner : .member, contactID: contactOf[$0], me: $0 == me,
                            avatarVersion: nil, devices: [1])
            })
    }

    /// Запись ленты группы с конвертом `envelope` от участника `sender`.
    private func item(_ id: String, sender: String, _ envelope: E2eEnvelopeOut, group: String? = nil) throws -> MessageFeedItem {
        try XCTUnwrap(MessageFeedItem(json: ["id": id, "seq": 1, "group_id": group ?? self.group, "sender_member_id": sender,
                                             "direction": "in", "created_at": 1,
                                             "envelope": ["type": envelope.type, "body": envelope.body, "sender_device_no": 1]]))
    }

    /// Расшифровка одной записи через обёртку с каталогом `groups`.
    private func opened(_ item: MessageFeedItem, _ engine: E2eEngine, _ groups: GroupsService) async throws -> MessageFeedItem {
        let server = FakeMessagesBackend()
        server.pages = [MessageFeedPage(items: [item], next: 1, more: false)]
        let sealed = SealedMessagesBackend(inner: server, engine: engine, secure: E2eEngineTests.Memory())
        sealed.groups = groups
        return try await sealed.feed(since: 0, limit: 50).items[0]
    }

    /// Не отправляем фразу только части семьи. После появления ключей повтор получает оба конверта.
    func testArrivalRequiresEveryMember() async throws {
        let server = E2eEngineTests.KeyServer()
        let alice = Member(server, "alice")
        alice.contacts = ["c-bob": "bob"]
        alice.members = [veraM: "vera"]
        let bob = Member(server, "bob")
        _ = await bob.engine.ready()
        let directory = Groups()
        directory.view = view(aliceM, [bobM: "c-bob"])
        let transport = FakeMessagesBackend()
        let sealed = SealedMessagesBackend(inner: transport, engine: alice.engine, secure: alice.memory)
        sealed.groups = GroupsService(backend: directory, engine: alice.engine, fileURL: nil)
        let message = OutgoingMessage(clientID: "f33", contactID: GroupChat.key(group), text: "Home", arrival: true)
        do {
            _ = try await sealed.send(message)
            XCTFail("Для Веры нет конверта")
        } catch MessageFailure.server(let code, _) { XCTAssertEqual(code, "e2e_required") }
        XCTAssertTrue(transport.sent.isEmpty)
        let vera = Member(server, "vera")
        _ = await vera.engine.ready()
        _ = try await sealed.send(message)
        XCTAssertEqual(Set(transport.sent.first?.envelopes?.compactMap(\.memberID) ?? []), [bobM, veraM])
    }

    /// Новая точка и конец трансляции приходят правкой в конверте; новичку, которого не было при начале, точка не уходит (C-0118).
    func testLocationUpdatesTravelInsideEnvelope() async throws {
        let server = E2eEngineTests.KeyServer()
        let alice = Member(server, "alice")
        alice.contacts = ["c-bob": "bob"]
        alice.members = [veraM: "vera"]
        let bob = Member(server, "bob")
        bob.contacts = ["c-alice": "alice"]
        for m in [alice, bob, Member(server, "vera")] { _ = await m.engine.ready() }
        let mine = Groups(), his = Groups()
        mine.view = view(aliceM, [bobM: "c-bob"])
        his.view = view(bobM, [aliceM: "c-alice"])
        let transport = FakeMessagesBackend()
        let sealed = SealedMessagesBackend(inner: transport, engine: alice.engine, secure: alice.memory)
        sealed.groups = GroupsService(backend: mine, engine: alice.engine, fileURL: nil)
        let at = Date(timeIntervalSince1970: 1_797_962_700)
        let point = ChatLocation(latitude: 52.51627, longitude: 13.3777, accuracy: 9, at: at, liveSeconds: 900)
        for (index, place) in [point, ChatLocation(at: at, liveSeconds: 900, ended: true)].enumerated() {
            try await sealed.updateLocation(LocationUpdate(id: "m1", clientID: "k1", contactID: GroupChat.key(group), text: "📍",
                                                           location: place, members: [bobM]))
            let envelopes = transport.sealedEdits[index].1
            XCTAssertEqual(envelopes.map(\.memberID), [bobM])
            let read = try await opened(item("m1", sender: aliceM, envelopes[0]), bob.engine,
                                        GroupsService(backend: his, engine: bob.engine, fileURL: nil))
            XCTAssertEqual(read.location?.latitude, place.latitude)
            XCTAssertEqual(read.location?.ended, place.ended)
        }
    }

    /// ERR-0372: Вера вступила после сообщения. Сервер называет её конверт лишним, повтор правки уходит одному Боре.
    /// Сменивший устройство Боря есть и в `missing`, поэтому из адресатов не выпадает.
    func testEditSkipsNewcomer() async throws {
        let server = E2eEngineTests.KeyServer()
        let alice = Member(server, "alice")
        alice.contacts = ["c-bob": "bob"]
        alice.members = [veraM: "vera"]
        for m in [alice, Member(server, "bob"), Member(server, "vera")] { _ = await m.engine.ready() }
        let mine = Groups()
        mine.view = view(aliceM, [bobM: "c-bob"])
        let transport = FakeMessagesBackend()
        let sealed = SealedMessagesBackend(inner: transport, engine: alice.engine, secure: alice.memory)
        sealed.groups = GroupsService(backend: mine, engine: alice.engine, fileURL: nil)
        let newcomer = veraM, old = bobM
        transport.sealedEditFailure = { envelopes in
            guard envelopes.contains(where: { $0.memberID == newcomer }) else { return nil }
            return GroupDevicesMismatch(json: ["code": "devices_mismatch", "missing": [["to": "member", "member_id": old, "device_no": 2]],
                                               "extra": [["to": "member", "member_id": newcomer, "device_no": 1],
                                                         ["to": "member", "member_id": old, "device_no": 1]]])
                .map(MessageFailure.groupMismatch)
        }
        try await sealed.edit(id: "m1", text: "Правка", contactID: GroupChat.key(group))
        XCTAssertEqual(transport.sealedEdits.map { Set($0.1.compactMap(\.memberID)) }, [[bobM, veraM], [bobM]])
        XCTAssertNil(GroupDevicesMismatch(json: ["code": "devices_mismatch", "missing": [["to": "peer", "device_no": 2]]]))
    }

    /// Упоминания (C-0052): в шифрованном содержимом `m`; получатель видит только годные.
    func testMentionsTravelInsideEnvelope() async throws {
        let server = E2eEngineTests.KeyServer()
        let alice = Member(server, "alice")
        alice.contacts = ["c-bob": "bob"]
        let bob = Member(server, "bob")
        bob.contacts = ["c-alice": "alice"]
        for m in [alice, bob] { _ = await m.engine.ready() }
        let aliceGroups = Groups()
        aliceGroups.view = view(aliceM, [bobM: "c-bob"])
        let aliceServer = FakeMessagesBackend()
        let sealed = SealedMessagesBackend(inner: aliceServer, engine: alice.engine, secure: E2eEngineTests.Memory())
        sealed.groups = GroupsService(backend: aliceGroups, engine: alice.engine, fileURL: nil)
        var message = OutgoingMessage(clientID: "k1", contactID: GroupChat.key(group), text: "@Боря, смотри")
        // Второй отрезок — не с «@»: отбросится у получателя.
        message.mentions = [ChatMention(memberID: bobM, offset: 0, length: 5), ChatMention(memberID: veraM, offset: 7, length: 3)]
        _ = try await sealed.send(message)
        let toBob = try XCTUnwrap(aliceServer.sent.last?.envelopes?.first { $0.memberID == bobM })

        let bobGroups = Groups()
        bobGroups.view = view(bobM, [aliceM: "c-alice"])
        let atBob = try await opened(try item("m1", sender: aliceM, toBob), bob.engine,
                                     GroupsService(backend: bobGroups, engine: bob.engine, fileURL: nil))
        XCTAssertEqual(atBob.text, "@Боря, смотри")
        XCTAssertEqual(atBob.mentions, [ChatMention(memberID: bobM, offset: 0, length: 5)])
    }

    /// Опрос (C-0070): `poll` в содержимом; голос и закрытие — сервисные `silent`, у получателя мимо ленты.
    func testPollAndVotesTravelInsideEnvelope() async throws {
        let server = E2eEngineTests.KeyServer()
        let alice = Member(server, "alice")
        alice.contacts = ["c-bob": "bob"]
        let bob = Member(server, "bob")
        bob.contacts = ["c-alice": "alice"]
        for m in [alice, bob] { _ = await m.engine.ready() }
        let aliceGroups = Groups()
        aliceGroups.view = view(aliceM, [bobM: "c-bob"])
        let aliceServer = FakeMessagesBackend()
        let sealed = SealedMessagesBackend(inner: aliceServer, engine: alice.engine, secure: E2eEngineTests.Memory())
        sealed.groups = GroupsService(backend: aliceGroups, engine: alice.engine, fileURL: nil)
        let chat = GroupChat.key(group)
        var poll = OutgoingMessage(clientID: "k1", contactID: chat, text: "📊 Куда?")
        poll.poll = ChatPoll(question: "Куда?", options: ["Море", "Горы"], multi: true, anon: true)
        _ = try await sealed.send(poll)
        var vote = OutgoingMessage(clientID: "k2", contactID: chat, text: "")
        vote.pollID = "P1"
        vote.choices = [0, 1]
        _ = try await sealed.send(vote)
        var close = OutgoingMessage(clientID: "k3", contactID: chat, text: "")
        close.pollID = "p1"
        _ = try await sealed.send(close)
        XCTAssertEqual(aliceServer.sent.map { $0.body["silent"] as? Bool }, [nil, true, true])
        let toBob = try aliceServer.sent.map { m in try XCTUnwrap(m.envelopes?.first { $0.memberID == bobM }) }

        let bobGroups = Groups()
        bobGroups.view = view(bobM, [aliceM: "c-alice"])
        let directory = GroupsService(backend: bobGroups, engine: bob.engine, fileURL: nil)
        var got: [MessageFeedItem] = []
        for (i, envelope) in toBob.enumerated() {
            got.append(try await opened(try item("m\(i)", sender: aliceM, envelope), bob.engine, directory))
        }
        XCTAssertEqual(got[0].poll, ChatPoll(question: "Куда?", options: ["Море", "Горы"], multi: true, anon: true))
        XCTAssertEqual(got[0].text, "📊 Куда?")
        XCTAssertEqual(got[1].pollAction?.pollID, "p1")
        XCTAssertEqual(got[1].pollAction?.ballot?.choices, [0, 1])
        XCTAssertTrue(got[1].skipped)
        XCTAssertEqual(got[2].pollAction, PollAction(pollID: "p1", memberID: aliceM, ballot: nil))
    }

    /// Ключ кадров звонка (C-0071): тихое адресное `call_key` — конверты только участникам из `only`, без моих устройств;
    /// у получателя — в канал ключей, мимо ленты; чужая identity в ключе не принимается.
    func testCallKeyGoesOnlyToNamedMembersAndSkipsFeed() async throws {
        let server = E2eEngineTests.KeyServer()
        let alice = Member(server, "alice")
        alice.contacts = ["c-bob": "bob"]
        alice.members = [veraM: "vera"]
        let bob = Member(server, "bob")
        bob.contacts = ["c-alice": "alice"]
        for m in [alice, bob, Member(server, "vera")] { _ = await m.engine.ready() }
        let aliceGroups = Groups()
        aliceGroups.view = view(aliceM, [bobM: "c-bob"])
        let aliceServer = FakeMessagesBackend()
        let sealed = SealedMessagesBackend(inner: aliceServer, engine: alice.engine, secure: E2eEngineTests.Memory())
        sealed.groups = GroupsService(backend: aliceGroups, engine: alice.engine, fileURL: nil)
        let bytes = Data((0..<32).map { UInt8($0) })
        let key = GroupCallKey(groupID: group, callID: "call-1", fromMember: aliceM, identity: "\(aliceM):1", key: bytes, index: 2)
        let sent = await sealed.sendCallKey(key, to: [bobM])
        XCTAssertTrue(sent)
        let message = try XCTUnwrap(aliceServer.sent.last)
        XCTAssertEqual(message.body["only"] as? [String], [bobM])
        XCTAssertEqual(message.body["silent"] as? Bool, true)
        XCTAssertEqual(message.envelopes?.map(\.memberID), [bobM])
        let toBob = try XCTUnwrap(message.envelopes?.first)

        let bobGroups = Groups()
        bobGroups.view = view(bobM, [aliceM: "c-alice"])
        let feed = FakeMessagesBackend()
        feed.pages = [MessageFeedPage(items: [try item("k1", sender: aliceM, toBob)], next: 1, more: false)]
        let atBob = SealedMessagesBackend(inner: feed, engine: bob.engine, secure: E2eEngineTests.Memory())
        atBob.groups = GroupsService(backend: bobGroups, engine: bob.engine, fileURL: nil)
        let channel = GroupCallKeyChannel()
        var got: [GroupCallKey] = []
        channel.onKey = { got.append($0) }
        atBob.callKeys = channel
        let opened = try await atBob.feed(since: 0, limit: 50).items[0]
        XCTAssertTrue(opened.skipped)
        XCTAssertNil(opened.text)
        XCTAssertEqual(got, [GroupCallKey(groupID: group, callID: "call-1", fromMember: aliceM, identity: "\(aliceM):1", key: bytes, index: 2)])

        // Аня не может выдать ключ за Веру; кривые длина и индекс — тоже мимо.
        let entry = try item("k2", sender: aliceM, toBob)
        let forged = E2eContent(group: group, svc: "call_key", call: "c", callIdentity: "\(veraM):1", callKey: bytes.base64EncodedString(), callKeyIndex: 0)
        XCTAssertNil(SealedMessagesBackend.callKey(forged, entry, groupID: group))
        let short = E2eContent(group: group, svc: "call_key", call: "c", callIdentity: "\(aliceM):1", callKey: "AAAA", callKeyIndex: 0)
        XCTAssertNil(SealedMessagesBackend.callKey(short, entry, groupID: group))
        let index = E2eContent(group: group, svc: "call_key", call: "c", callIdentity: "\(aliceM):1", callKey: bytes.base64EncodedString(), callKeyIndex: 16)
        XCTAssertNil(SealedMessagesBackend.callKey(index, entry, groupID: group))
        XCTAssertNil(SealedMessagesBackend.callKey(forged, entry, groupID: nil))
    }

    /// Вера не в контактах. После переноса libsignal по-прежнему адресуется устройству 1,
    /// хотя у нового телефона в LiveKit другая identity. Обычная смена ключа не расходует новые связки.
    func testReturningMemberGetsCallKeyOnNewPhoneOnly() async throws {
        let server = E2eEngineTests.KeyServer()
        let alice = Member(server, "alice")
        alice.contacts = ["c-bob": "bob"]
        alice.members = [veraM: "vera"]
        let old = Member(server, "vera")
        for member in [alice, Member(server, "bob"), old] { _ = await member.engine.ready() }
        let directory = Groups()
        directory.view = view(aliceM, [bobM: "c-bob"])
        let outbox = FakeMessagesBackend()
        let sender = SealedMessagesBackend(inner: outbox, engine: alice.engine, secure: alice.memory)
        sender.groups = GroupsService(backend: directory, engine: alice.engine, fileURL: nil)
        let keys = GroupCallKeyChannel()
        sender.callKeys = keys
        let ring = GroupCallKeyRing(groupID: group, callID: "call", identity: "\(aliceM):2")
        ring.serverMembers([ring.identity, "\(bobM):1", "\(veraM):1"], refreshed: true)
        let first = try XCTUnwrap(ring.joined(["\(bobM):1", "\(veraM):1"]))
        let sent = await keys.send(first)
        XCTAssertTrue(sent)
        ring.sent(first)
        let original = try XCTUnwrap(outbox.sent.last?.envelopes?.first { $0.memberID == veraM })
        let address = GroupRecipient(memberID: aliceM, contactID: nil).address(group)
        let earlier = try XCTUnwrap(item("first", sender: aliceM, original).envelope)
        XCTAssertNotNil(old.engine.open(contactID: address, outgoing: false, earlier))
        let rotation = try XCTUnwrap(ring.serverMembers([ring.identity, "\(veraM):1"], refreshed: false))
        let rotated = await keys.send(rotation)
        XCTAssertTrue(rotated)
        XCTAssertEqual(alice.memberAsks.count, 1)

        // Как при восстановлении по фразе или commit: та же учётная запись, совершенно новая связка.
        let next = Member(server, "vera")
        let oldSigned = try XCTUnwrap(server.kyber["vera:1"]?.first)
        server.prekeys["vera:1"] = nil
        server.kyber["vera:1"] = nil
        _ = await next.engine.ready()
        let beforeReturn = try XCTUnwrap(ring.serverMembers([ring.identity], refreshed: false))
        XCTAssertTrue(beforeReturn.members.isEmpty)
        XCTAssertNil(ring.left("\(veraM):1"))
        ring.serverMembers([ring.identity, "\(veraM):2"], refreshed: true)
        let returned = try XCTUnwrap(ring.joined(["\(veraM):2"]))
        // Неподходящая подпись в новой связке не даёт права воспользоваться старым сеансом.
        server.kyber["vera:1"]?.insert(oldSigned, at: 0)
        let invalid = await keys.send(returned)
        XCTAssertFalse(invalid)
        // И на следующей смене ключа без новых входов запрет продолжает действовать.
        server.kyber["vera:1"]?.insert(oldSigned, at: 0)
        let repeated = await sender.sendCallKey(returned.key, to: returned.members, newcomers: [])
        XCTAssertFalse(repeated)
        XCTAssertEqual(outbox.sent.count, 2)
        let delivered = await keys.send(returned)
        XCTAssertTrue(delivered)
        XCTAssertEqual(alice.memberAsks, Array(repeating: "\(group)/\(veraM)", count: 4))
        let envelope = try XCTUnwrap(outbox.sent.last?.envelopes?.first)
        XCTAssertEqual(envelope.deviceNo, 1)
        let incoming = try item("return", sender: aliceM, envelope)
        let encrypted = try XCTUnwrap(incoming.envelope)
        XCTAssertNil(old.engine.open(contactID: address, outgoing: false, encrypted))
        let plain = try XCTUnwrap(next.engine.open(contactID: address, outgoing: false, encrypted))
        let content = try JSONDecoder().decode(E2eContent.self, from: plain)
        XCTAssertTrue(SealedMessagesBackend.callKey(content, incoming, groupID: group) == beforeReturn.key)
    }

    /// Отправка группе: конверт каждому участнику; Боря и Вера читают, чужая группа — заглушка.
    func testGroupMessageSealedPerMemberAndOpenedWithName() async throws {
        let server = E2eEngineTests.KeyServer()
        let alice = Member(server, "alice")
        alice.contacts = ["c-bob": "bob"]
        alice.members = [veraM: "vera"]
        let bob = Member(server, "bob")
        bob.contacts = ["c-alice": "alice"]
        let vera = Member(server, "vera")
        for m in [alice, bob, vera] { _ = await m.engine.ready() }

        let aliceGroups = Groups()
        aliceGroups.view = view(aliceM, [bobM: "c-bob"])
        let directory = GroupsService(backend: aliceGroups, engine: alice.engine, fileURL: nil)
        let aliceServer = FakeMessagesBackend()
        let sealed = SealedMessagesBackend(inner: aliceServer, engine: alice.engine, secure: E2eEngineTests.Memory())
        sealed.groups = directory
        sealed.myName = { "Аня" }
        _ = try await sealed.send(OutgoingMessage(clientID: "k1", contactID: GroupChat.key(group), text: "всем привет"))
        let out = try XCTUnwrap(aliceServer.sent.last)
        XCTAssertEqual(out.body["group_id"] as? String, group)
        XCTAssertNil(out.body["contact_id"])
        let envelopes = try XCTUnwrap(out.envelopes)
        XCTAssertEqual(Set(envelopes.compactMap(\.memberID)), [bobM, veraM])
        XCTAssertTrue(envelopes.allSatisfy { $0.to == "member" && $0.type == "prekey" })
        XCTAssertEqual(alice.memberAsks, ["\(group)/\(veraM)"], "не контакту — связки участника группы")
        let toBob = try XCTUnwrap(envelopes.first { $0.memberID == bobM })
        let toVera = try XCTUnwrap(envelopes.first { $0.memberID == veraM })

        let bobGroups = Groups()
        bobGroups.view = view(bobM, [aliceM: "c-alice"])
        let atBob = try await opened(try item("m1", sender: aliceM, toBob), bob.engine,
                                     GroupsService(backend: bobGroups, engine: bob.engine, fileURL: nil))
        XCTAssertEqual(atBob.text, "всем привет")
        XCTAssertEqual(atBob.senderName, "Аня")
        XCTAssertEqual(atBob.contactID, GroupChat.key(group))

        let veraGroups = Groups()
        veraGroups.view = view(veraM, [:])
        let atVera = try await opened(try item("m1", sender: aliceM, toVera), vera.engine,
                                      GroupsService(backend: veraGroups, engine: vera.engine, fileURL: nil))
        XCTAssertEqual(atVera.text, "всем привет")

        // Тот же конверт, выданный за сообщение другой группы, — не наш.
        let other = "99999999-9999-9999-9999-999999999999"
        let forgedGroups = Groups()
        var forgedView = view(bobM, [aliceM: "c-alice"])
        forgedView.group = ChatGroup(id: other, title: "Чужая", photoVersion: nil, myRole: .member, myMemberID: bobM,
                                     joinApproval: true, muted: false, memberCount: 3, createdAt: Date())
        forgedGroups.view = forgedView
        let rejected = try await opened(try item("m2", sender: aliceM, toBob, group: other), bob.engine,
                                        GroupsService(backend: forgedGroups, engine: bob.engine, fileURL: nil))
        XCTAssertEqual(rejected.text, SealedMessagesBackend.unreadable)
    }

    /// Запись ленты группы: ключ чата, отправитель, реакции участников — и в сообщении после слияния.
    func testFeedItemGroupFields() throws {
        let item = try XCTUnwrap(MessageFeedItem(json: ["id": "M1", "seq": 5, "contact_id": NSNull(), "group_id": group,
                                                        "sender_member_id": aliceM, "direction": "in",
                                                        "reactions": ["mine": NSNull(), "peer": NSNull(), "members": [bobM: "👍"]]]))
        XCTAssertEqual(item.contactID, GroupChat.key(group))
        XCTAssertEqual(item.senderMemberID, aliceM)
        XCTAssertEqual(item.memberReactions, [bobM: "👍"])
        var message = ChatMessage(item: item, contactID: try XCTUnwrap(item.contactID))
        message.apply(item)
        XCTAssertEqual(message.memberReactions, [bobM: "👍"])
        XCTAssertEqual(GroupChat.groupID(message.contactID), group)
    }

    /// Каталог: снимок на диске после перезапуска; group_not_found — группа уходит из списка.
    func testDirectorySnapshotSurvivesRestartAndDropsOnNotFound() async throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("groups-\(UUID().uuidString).json")
        defer { try? FileManager.default.removeItem(at: file) }
        let backend = Groups()
        backend.view = view(bobM, [aliceM: "c-alice"])
        let directory = GroupsService(backend: backend, engine: nil, fileURL: file)
        try await directory.refresh()
        XCTAssertEqual(directory.groups.first?.group.title, "Семья")
        let restarted = GroupsService(backend: Groups(), engine: nil, fileURL: file)
        XCTAssertEqual(restarted.groups.first?.members.count, 3)
        XCTAssertEqual(restarted.groups.first?.member(aliceM)?.contactID, "c-alice")
        backend.view = nil
        try? await directory.refresh(group)
        XCTAssertTrue(directory.groups.isEmpty)
        let none = await directory.recipients(group)
        XCTAssertNil(none)
    }
}
