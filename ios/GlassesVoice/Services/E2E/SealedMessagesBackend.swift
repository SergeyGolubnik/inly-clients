//
//  SealedMessagesBackend.swift
//  Inly · Сквозное шифрование
//
//  Что делает: обёртка сервера сообщений: исходящий текст, правку и ключ вложения шифрует конвертами, ленту
//  расшифровывает; файл вложения шифрует до загрузки (AES-256-GCM по частям) и расшифровывает при скачивании.
//  Зачем: экраны, история и отправка не знают о шифровании (C-0049, protocol/e2e.md). У собеседника без ключей или при
//  выключенном E2E — открыто. Формат — как SealedMessagesBackend.kt / SealedAttachments.kt на Android.
//  Связи: оборачивает BackendMessagesService; шифрует E2eEngine; ключи вложений — Keychain (E2eAttachmentKey),
//  содержимое конверта — E2eContent.
//

import CryptoKit
import Foundation

/// Сервер сообщений со сквозным шифрованием.
@MainActor
final class SealedMessagesBackend: MessagesBackendProviding {
    /// Текст сообщения, которое не удалось расшифровать.
    static let unreadable = L10n.Chat.messageUnreadable
    /// Часть файла до шифрования (с тегом 16 байт — меньше предела части сервера 768 КБ).
    static let chunk = 512 * 1024
    /// Сколько раз одно устройство просит переотправить одно сообщение (сервер — до 3).
    private static let retryAsks = 2

    /// Сервер сообщений без шифрования — под ним.
    private let inner: MessagesBackendProviding
    /// Движок сквозного шифрования.
    private let engine: E2eEngine
    /// Защищённое хранилище для ключей вложений.
    private let secure: SecureStoring
    /// Группы (C-0051): получатели и адрес отправителя; nil — сборка без групп.
    var groups: GroupsService?
    /// Моё имя для содержимого сообщений группы (`n`); nil — не задано.
    var myName: () -> String? = { nil }
    /// Канал ключей кадров групповых звонков (C-0071): входящие `call_key` — туда, исходящие — отсюда.
    var callKeys: GroupCallKeyChannel? {
        didSet {
            callKeys?.sender = { [weak self] change in
                await self?.sendCallKey(change.key, to: change.members, newcomers: change.newcomers) ?? false
            }
        }
    }
    /// Ключи эпох каналов (C-0073): входящие `channel_key` — туда (только от автора), исходящие — отсюда пачками.
    var channelKeys: ChannelKeyChannel? {
        didSet {
            channelKeys?.sender = { [weak self] groupID, keys, members in
                await self?.sendChannelKeys(groupID, keys, to: members) ?? false
            }
        }
    }

    /// Запоминает оборачиваемый сервер, движок и хранилище ключей.
    init(inner: MessagesBackendProviding, engine: E2eEngine, secure: SecureStoring) {
        self.inner = inner
        self.engine = engine
        self.secure = secure
    }

    // MARK: - Сообщения

    /// Сервисное «таймер исчезающих» (`svc`, e2e.md § «Исчезающие сообщения»).
    static let svcTimer = "dt"
    /// Изменение списка покупок в обычной группе (C-0112).
    static let svcShopping = "shopping"
    /// Календарь группы (C-0115).
    static let svcCalendar = "calendar"
    /// Альбомы группы (C-0116).
    static let svcAlbum = "album"
    /// Сервисное «голос в опросе» (C-0070).
    static let svcVote = "vote"
    /// Сервисное «опрос закрыт» (C-0070).
    static let svcPollClose = "poll_close"
    /// Сервисное «ключ кадров группового звонка» (C-0071).
    static let svcCallKey = "call_key"
    /// Сервисное «ключи эпох канала» (C-0073, channels.md § «Ключ канала»).
    static let svcChannelKey = "channel_key"
    /// Пачка `channel_key`: не больше конвертов (сервер — до 320 со своими) и тела с запасом до 1 МБ.
    static let channelKeyEnvelopes = 280
    /// Предел пачки ключей в байтах.
    static let channelKeyBytes = 800_000

    /// `lp` отправляемого: годное для `text`; `img` — только если вложение `key` и правда уходит (ADR-073).
    private static func sent(_ preview: LinkPreview?, _ text: String, _ key: E2eAttachmentKey?) -> LinkPreview? {
        guard var preview, preview.fits(text) else { return nil }
        if key == nil { preview.image = false }
        return preview
    }

    /// Служебное содержимое обычной группы, которого не видно в ленте.
    private static let groupData = [svcShopping, svcCalendar, svcAlbum]

    /// Покупка, событие или альбом: только в обычную группу и только в конвертах.
    private func sendGroupData(_ message: OutgoingMessage) async throws -> SentMessage {
        guard let groupID = GroupChat.groupID(message.contactID) else { throw MessageFailure.rejected }
        let shop = message.shop?.normalized
        let cal = shop == nil ? message.cal?.normalized : nil
        // Копия фото идёт только вместе с ключом своего файла.
        let key = message.attachmentID.flatMap(attachmentKey)
        let alb = shop == nil && cal == nil ? message.alb?.complete(hasFile: key != nil) : nil
        guard shop != nil || cal != nil || alb != nil else { throw MessageFailure.rejected }
        guard let entry = await groups?.entry(groupID) else { throw MessageFailure.network("group seal") }
        guard !entry.group.isChannel else { throw MessageFailure.rejected }
        let svc = shop != nil ? Self.svcShopping : cal != nil ? Self.svcCalendar : Self.svcAlbum
        let content = E2eContent(attachment: alb != nil ? key : nil, group: groupID, svc: svc, shop: shop, cal: cal, alb: alb)
        return try await sendGroupContent(message, content, groupID)
    }

    /// Отправляет сообщение: текст и ключ вложения — конвертами, без ключей собеседника — открыто.
    func send(_ message: OutgoingMessage) async throws -> SentMessage {
        if message.sealedOnly, let id = GroupChat.groupID(message.contactID) {
            guard let entry = await groups?.entry(id) else { throw MessageFailure.network("group seal") }
            guard !entry.group.isChannel else { throw MessageFailure.notFound }
        }
        if message.shop != nil || message.cal != nil || message.alb != nil { return try await sendGroupData(message) }
        if message.pollID != nil { return try await sendPollAction(message) }
        let key = message.attachmentID.flatMap(attachmentKey)
        // Срок исчезающего (C-0068): в каждое новое сообщение; сервисное — только в личном чате.
        let isGroup = GroupChat.groupID(message.contactID) != nil
        let svc = message.disappearSet != nil && !isGroup ? Self.svcTimer : nil
        let dt = svc != nil ? message.disappearSet : message.disappearS.flatMap { $0 > 0 ? $0 : nil }
        guard !message.text.isEmpty || key != nil || svc != nil else { return try await inner.send(message) }
        if let groupID = GroupChat.groupID(message.contactID) {
            let content = E2eContent(text: message.text.isEmpty ? nil : message.text, attachment: key, group: groupID, name: myName(),
                                     mentions: message.mentions, linkPreview: Self.sent(message.linkPreview, message.text, key),
                                     videoNote: message.videoNote && key != nil ? true : nil, dt: dt,
                                     poll: message.poll.map(PollContent.init), sticker: message.sticker,
                                     arrival: message.arrivalMark.map(ArrivalContent.init), location: message.location.map { LocationContent($0) },
                                     stickerEmoji: key != nil ? message.stickerEmoji : nil)
            return try await sendGroupContent(message, content, groupID)
        }
        let content = E2eContent(text: message.text.isEmpty ? nil : message.text, attachment: key,
                                 linkPreview: Self.sent(message.linkPreview, message.text, key),
                                 videoNote: message.videoNote && key != nil ? true : nil, dt: dt, svc: svc,
                                 sticker: message.sticker, arrival: message.arrivalMark.map(ArrivalContent.init),
                                 location: message.location.map { LocationContent($0) }, sos: message.sos.map(SosContent.init),
                                 stickerEmoji: key != nil ? message.stickerEmoji : nil)
        let sent = try await sealed(contactID: message.contactID, content, requireSealed: message.sealedOnly) { envelopes in
            // Сервисное открыто не уходит: у собеседника старая сборка — пустое сообщение ему ни к чему.
            if envelopes == nil, svc != nil { throw MessageFailure.peerOutdated }
            var copy = message
            copy.envelopes = envelopes
            return try await self.inner.send(copy)
        }
        if let bytes = try? JSONEncoder().encode(content) { engine.keepSent([message.clientID, sent.id], bytes) }
        return sent
    }

    /// Общая доставка всем участникам и другим своим устройствам с поддержкой retry/reseal.
    private func sendGroupContent(_ message: OutgoingMessage, _ content: E2eContent, _ groupID: String) async throws -> SentMessage {
        let sent = try await sealedGroup(groupID, content, requireAll: message.sealedOnly) { envelopes in
            var copy = message
            copy.envelopes = envelopes
            return try await self.inner.send(copy)
        }
        if let bytes = try? JSONEncoder().encode(content) { engine.keepSent([message.clientID, sent.id], bytes) }
        return sent
    }

    /// Голос или закрытие опроса группы (C-0070): сервисное `vote`/`poll_close` без текста, только шифрованное.
    private func sendPollAction(_ message: OutgoingMessage) async throws -> SentMessage {
        guard let groupID = GroupChat.groupID(message.contactID) else { throw MessageFailure.peerOutdated }
        let content = E2eContent(group: groupID, svc: message.choices == nil ? Self.svcPollClose : Self.svcVote,
                                 pollID: message.pollID, choices: message.choices)
        return try await sealedGroup(groupID, content) { envelopes in
            var copy = message
            copy.envelopes = envelopes
            return try await self.inner.send(copy)
        }
    }

    /// Ключ кадров группового звонка (C-0071, ADR-078): сервисное `call_key`, тихое и адресное — конверты только
    /// устройствам участников `members`, без моих устройств; ни в ленту, ни в историю. true — сервер принял.
    func sendCallKey(_ key: GroupCallKey, to members: [String], newcomers: Set<String>? = nil) async -> Bool {
        let content = E2eContent(group: key.groupID, svc: Self.svcCallKey, call: key.callID, callIdentity: key.identity,
                                 callKey: key.key.base64EncodedString(), callKeyIndex: key.index)
        var message = OutgoingMessage(clientID: UUID().uuidString.lowercased(), contactID: GroupChat.key(key.groupID), text: "")
        message.only = members
        do {
            _ = try await sealedGroup(key.groupID, content, only: Set(members), callKeyNewcomers: newcomers ?? Set(members)) { envelopes in
                var copy = message
                copy.envelopes = envelopes
                return try await self.inner.send(copy)
            }
            return true
        } catch {
            AppLog.shared.note(.talk, "звонок группы: ключ не ушёл (\(error))")
            return false
        }
    }

    /// Ключи эпох канала (C-0073, ADR-080): сервисное `channel_key` с `ks` — все эпохи, тихое и адресное, пачками;
    /// свой `member_id` в `members` — конверты моим другим устройствам. false — хоть одна пачка не ушла.
    func sendChannelKeys(_ groupID: String, _ keys: [Int: Data], to members: [String]) async -> Bool {
        guard let entry = await groups?.entry(groupID) else { return false }
        let me = entry.group.myMemberID
        let ks = keys.sorted { $0.key < $1.key }.map { ChannelEpochKey(ep: $0.key, k: $0.value.base64EncodedString()) }
        let content = E2eContent(group: groupID, svc: Self.svcChannelKey, channelKeys: ks)
        // Конверт ≈ содержимое в base64 с заголовком: столько, чтобы пачка влезла в тело запроса.
        let perEnvelope = ((try? JSONEncoder().encode(content).count) ?? 1000) * 4 / 3 + 400
        let limit = min(Self.channelKeyEnvelopes, max(1, Self.channelKeyBytes / perEnvelope))
        // Своё единственное устройство себе не шлёт.
        var seen = Set<String>()
        let targets = members.filter { seen.insert($0).inserted && ($0 != me || (entry.member(me)?.devices.count ?? 0) > 1) }
        var batches: [[String]] = []
        var used = limit
        for id in targets {
            let devices = max(1, entry.member(id)?.devices.count ?? 1)
            if used + devices > limit {
                batches.append([])
                used = 0
            }
            batches[batches.count - 1].append(id)
            used += devices
        }
        var ok = true
        for batch in batches {
            var message = OutgoingMessage(clientID: UUID().uuidString.lowercased(), contactID: GroupChat.key(groupID), text: "")
            message.only = batch
            do {
                _ = try await sealedGroup(groupID, content, only: Set(batch), toSelf: batch.contains(me)) { envelopes in
                    var copy = message
                    copy.envelopes = envelopes
                    return try await self.inner.send(copy)
                }
            } catch {
                AppLog.shared.note(.talk, "канал: ключ не ушёл (\(error))")
                ok = false
            }
        }
        return ok
    }

    /// Ключи эпох из `channel_key` (C-0073): только канал и только от автора (owner/admin; состав мог устареть —
    /// перечитать один раз); эпоха ≥ 1, ключ 32 байта, остальное мимо.
    private func acceptChannelKeys(_ content: E2eContent, _ item: MessageFeedItem, groupID: String) async {
        guard let channelKeys, let groups else { return }
        // Моё с другого устройства (`to: self`) — от меня самого.
        let sender = item.outgoing ? await groups.entry(groupID)?.group.myMemberID : item.senderMemberID
        guard let member = sender?.lowercased() else { return }
        if groups.find(groupID)?.member(member)?.role.canManage != true { try? await groups.refresh(groupID) }
        guard let entry = groups.find(groupID), entry.group.isChannel, entry.member(member)?.role.canManage == true else {
            AppLog.shared.note(.talk, "канал: ключ не от автора — мимо")
            return
        }
        var keys: [Int: Data] = [:]
        for k in content.channelKeys ?? [] {
            if k.ep >= 1, let data = Data(base64Encoded: k.k), data.count == ChannelCipher.keyBytes { keys[k.ep] = data }
        }
        if channelKeys.receive(groupID, keys) { AppLog.shared.note(.talk, "канал: ключи приняты (\(keys.count))") }
    }

    /// Ключ кадров из `call_key`: только из группы, от своего участника (identity начинается с его member_id),
    /// 32 байта, индекс 0…15; иначе nil (group-calls.md § E2EE).
    static func callKey(_ content: E2eContent, _ item: MessageFeedItem, groupID: String?) -> GroupCallKey? {
        guard let groupID, let member = item.senderMemberID?.lowercased(), let identity = content.callIdentity?.lowercased(),
              groupCallMember(identity) == member, let call = content.call?.lowercased(),
              let index = content.callKeyIndex, (0..<GroupCallKeyRing.ring).contains(index),
              let raw = content.callKey, let bytes = Data(base64Encoded: raw), bytes.count == GroupCallKeyRing.keyBytes else { return nil }
        return GroupCallKey(groupID: groupID, callID: call, fromMember: member, identity: identity, key: bytes, index: index)
    }

    /// Голос (`vote`) или закрытие (`poll_close`) опроса группы из содержимого; иначе nil.
    private static func pollAction(_ content: E2eContent, _ item: MessageFeedItem, isGroup: Bool) -> PollAction? {
        guard isGroup, let pollID = content.pollID?.lowercased(), let member = item.senderMemberID else { return nil }
        switch content.svc {
        case svcVote:
            return PollAction(pollID: pollID, memberID: member,
                              ballot: PollBallot(choices: content.choices ?? [], at: item.createdAt, seq: item.seq))
        case svcPollClose: return PollAction(pollID: pollID, memberID: member, ballot: nil)
        default: return nil
        }
    }

    /// Правит сообщение: новый текст — конвертами, без ключей собеседника — открыто.
    func edit(id: String, text: String, contactID: String) async throws {
        try await edit(id: id, text: text, contactID: contactID, mentions: [])
    }

    /// Правка с упоминаниями группы (C-0052).
    func edit(id: String, text: String, contactID: String, mentions: [ChatMention]) async throws {
        try await edit(id: id, text: text, contactID: contactID, mentions: mentions, linkPreview: nil, requireSealed: false)
    }

    /// Правка с упоминаниями и превью ссылки (C-0053): вложение правка не меняет — превью решил MessagesService.
    func edit(id: String, text: String, contactID: String, mentions: [ChatMention],
              linkPreview: LinkPreview?, requireSealed: Bool) async throws {
        let preview = linkPreview?.fits(text) == true ? linkPreview : nil
        if let groupID = GroupChat.groupID(contactID) {
            let content = E2eContent(text: text, group: groupID, name: myName(), mentions: mentions, linkPreview: preview)
            try await sealedGroup(groupID, content, requireAll: requireSealed, edit: true) { envelopes in
                try await self.inner.editSealed(id: id, envelopes: envelopes)
            }
            if let bytes = try? JSONEncoder().encode(content) { engine.keepSent([id], bytes) }
            return
        }
        let content = E2eContent(text: text, linkPreview: preview)
        try await sealed(contactID: contactID, content, requireSealed: requireSealed) { envelopes in
            if let envelopes { try await self.inner.editSealed(id: id, envelopes: envelopes) } else {
                try await self.inner.edit(id: id, text: text, contactID: contactID)
            }
        }
        if let bytes = try? JSONEncoder().encode(content) { engine.keepSent([id], bytes) }
    }

    /// Правка готовыми конвертами — как есть, без шифрования.
    func editSealed(id: String, envelopes: [E2eEnvelopeOut]) async throws {
        try await inner.editSealed(id: id, envelopes: envelopes)
    }

    /// Точка трансляции (C-0118): правка того же сообщения. В группе — только тем, кто был при начале и остался: сервер
    /// не принимает конверты вступившим позже. Для переотправки храним лишь последнее содержимое.
    func updateLocation(_ update: LocationUpdate) async throws {
        let groupID = GroupChat.groupID(update.contactID)
        let content = E2eContent(text: update.text, group: groupID, name: groupID == nil ? nil : myName(),
                                 location: LocationContent(update.location))
        if let groupID {
            try await sealedGroup(groupID, content, only: update.members ?? [], toSelf: true) { envelopes in
                try await self.inner.editSealed(id: update.id, envelopes: envelopes)
            }
        } else {
            try await sealed(contactID: update.contactID, content, requireSealed: true) { envelopes in
                try await self.inner.editSealed(id: update.id, envelopes: envelopes ?? [])
            }
        }
        if let bytes = try? JSONEncoder().encode(content) { engine.keepSent([update.clientID, update.id], bytes) }
    }

    /// Конверты с координатами, прочитанные прошлыми порциями: их расшифрованный кэш больше не нужен (C-0118).
    private var located: [E2eEnvelopeIn] = []

    /// Стирает кэш точек прошлых порций: они уже в истории на диске, а прежние координаты хранить нельзя.
    private func forgetLocated() {
        located.forEach(engine.forgetOpened)
        located.removeAll()
    }

    /// Лента с расшифрованными сообщениями; конверт в записи больше не нужен.
    func feed(since: Int, limit: Int) async throws -> MessageFeedPage {
        // Ключи публикуются до ленты: устройство, которое ещё не писало, тоже получает шифрованное (ERR-0066).
        _ = await engine.ready()
        forgetLocated()
        let page = try await inner.feed(since: since, limit: limit)
        var failed: [String] = []
        var items: [MessageFeedItem] = []
        for item in page.items { items.append(await opened(item, failed: &failed)) }
        for id in failed { await askRetry(id) }
        // Последняя порция ленты — ответить на просьбы переотправить (C-0064).
        if !page.more { await answerRetries() }
        return MessageFeedPage(items: items, next: page.next, more: page.more)
    }

    /// Не расшифровалось `id` — просим отправителя переотправить (не больше двух раз с этого устройства).
    private func askRetry(_ id: String) async {
        guard engine.retryAttempts(id) < Self.retryAsks else { return }
        let queued = (try? await inner.requestRetry(id: id)) != nil
        if queued { engine.retryAttempts(id, bump: true) }
        AppLog.shared.note(.talk, "e2e: просьба переотправить — \(queued ? "отправлена" : "не ушла")")
    }

    /// Просьбы к этому устройству: новый сеанс с тем, кто не расшифровал, и тот же текст заново (ADR-068).
    private func answerRetries() async {
        guard let retries = try? await inner.retries() else { return }
        for retry in retries {
            let plain = engine.sentContent(retry.messageID, retry.clientID)
            var envelope: E2eEnvelopeOut?
            // Адрес: участник группы — по member_id, собеседник — contact_id, своё — self.
            var name: String? = retry.contactID
            if let group = retry.groupID, retry.to == "member" {
                name = nil
                if let member = retry.memberID { name = await groups?.senderAddress(group, member) }
            }
            if let plain, let name {
                envelope = await engine.reseal(contactID: name, toSelf: retry.to == "self", deviceNo: retry.deviceNo, plain,
                                               memberID: retry.to == "member" ? retry.memberID : nil)
            }
            do {
                try await inner.reseal(id: retry.messageID, envelopes: envelope.map { [$0] } ?? [],
                                       skip: envelope == nil ? [(retry.to, retry.deviceNo, retry.memberID)] : [])
                AppLog.shared.note(.talk, "e2e: просьба переотправить — \(envelope != nil ? "переотправлено" : "нечем")")
            } catch {
                AppLog.shared.note(.talk, "e2e: просьба переотправить — сервер не принял")
            }
        }
    }

    /// Шифрует и отправляет; devices_mismatch или e2e_required (порог Ф6) — связки заново и один повтор.
    private func sealed<T>(contactID: String, _ content: E2eContent, requireSealed: Bool,
                           _ send: ([E2eEnvelopeOut]?) async throws -> T) async throws -> T {
        let bytes = try JSONEncoder().encode(content)
        for attempt in 0..<2 {
            let envelopes = requireSealed
                ? try await engine.sealRequired(contactID: contactID, bytes)
                : await engine.seal(contactID: contactID, bytes)
            do {
                return try await send(envelopes)
            } catch MessageFailure.server(let code, _) where ["devices_mismatch", "e2e_required"].contains(code) && attempt == 0 {
                engine.forgetDevices(contactID)
                engine.forgetDevices(E2eEngine.selfName)
            }
        }
        throw MessageFailure.rejected
    }

    /// Группа (C-0051): шифрует всем участникам и моим другим устройствам; devices_mismatch — состав группы и связки
    /// заново, один повтор. Открыто группы не пишут: не вышло — ошибка сети. Правка (`edit`) идёт только видевшим
    /// сообщение: кого сервер назвал лишним, того повтор пропускает (ADR-109). Попыток у неё три: обновлённый состав
    /// может впервые показать новичка.
    @discardableResult
    private func sealedGroup<T>(_ groupID: String, _ content: E2eContent, only: Set<String>? = nil, toSelf: Bool? = nil,
                                callKeyNewcomers: Set<String>? = nil, requireAll: Bool = false, edit: Bool = false,
                                _ send: ([E2eEnvelopeOut]) async throws -> T) async throws -> T {
        let bytes = try JSONEncoder().encode(content)
        let attempts = edit ? 3 : 2
        var outsiders = Set<String>()
        for attempt in 0..<attempts {
            guard let groups, let all = await groups.recipients(groupID) else { throw MessageFailure.network("group seal") }
            // Адресное (`only`, C-0071): только эти участники и без моих устройств.
            let recipients = all.filter { member in
                let id = member.memberID.lowercased()
                return only?.contains(id) != false && !outsiders.contains(id)
            }
            // Свои устройства — если `toSelf` (ключи канала, C-0073), иначе только у неадресного.
            guard let envelopes = await engine.sealGroup(groupID: groupID, recipients, bytes, toSelf: toSelf ?? (only == nil),
                                                        callKeyNewcomers: callKeyNewcomers) else {
                throw MessageFailure.network("group seal")
            }
            if requireAll {
                // Проверяем участников, а не число устройств. Копии себе недостаточно.
                let covered = Set(envelopes.compactMap(\.memberID))
                let missing = recipients.filter { !covered.contains($0.memberID) }
                for member in missing { engine.forgetDevices(member.address(groupID)) }
                guard !recipients.isEmpty, missing.isEmpty else { throw MessageFailure.server(code: "e2e_required", status: 409) }
            }
            do {
                return try await send(envelopes)
            } catch let failure as MessageFailure where failure.code == "devices_mismatch" && attempt < attempts - 1 {
                if edit, case .groupMismatch(let mismatch) = failure { outsiders.formUnion(mismatch.outsiders(envelopes)) }
                try? await groups.refresh(groupID)
                for r in recipients { engine.forgetDevices(r.address(groupID)) }
                engine.forgetDevices(E2eEngine.selfName)
            }
        }
        throw MessageFailure.network("group seal")
    }

    /// Адрес отправителя записи: в группе — по member_id (контакт — сеанс личного чата), своё и личное — как есть.
    private func senderAddress(_ item: MessageFeedItem) async -> String? {
        guard let groupID = GroupChat.groupID(item.contactID), !item.outgoing else { return item.contactID }
        guard let member = item.senderMemberID else { return nil }
        return await groups?.senderAddress(groupID, member)
    }

    /// Запись ленты с конвертом → с текстом; не вышло — заглушка, id — в `failed` (просьба переотправить). Вложение
    /// заглушки не скачивается: без ключа это шифротекст, а после «сохранил» сервер стёр бы файл (ERR-0082).
    private func opened(_ item: MessageFeedItem, failed: inout [String]) async -> MessageFeedItem {
        guard let envelope = item.envelope else { return item }
        var out = item
        out.envelope = nil
        guard !item.deleted else { return out }
        let groupID = GroupChat.groupID(item.contactID)
        let address = await senderAddress(item)
        // Конверт из чужой группы отклоняем. Для покупок, календаря и альбомов ниже обязательна точная сверка g без пузыря-заглушки.
        guard let plain = engine.open(contactID: address, outgoing: item.outgoing, envelope),
              let content = try? JSONDecoder().decode(E2eContent.self, from: plain),
              Self.groupData.contains(content.svc ?? "") || groupID == nil || content.group == nil || content.group == groupID else {
            out.text = Self.unreadable
            out.attachment?.available = false
            failed.append(item.id)
            return out
        }
        // Сервисное (C-0068): `dt` — смена таймера личного чата; неизвестный `svc` — мимо ленты (e2e.md).
        if let svc = content.svc {
            if Self.groupData.contains(svc) {
                out.text = nil
                out.attachment = nil
                if let groupID, content.group == groupID, let entry = await groups?.entry(groupID), !entry.group.isChannel {
                    out.shop = svc == Self.svcShopping ? content.shop : nil
                    out.cal = svc == Self.svcCalendar ? content.cal : nil
                    if svc == Self.svcAlbum { openAlbum(content, item, &out) }
                }
                out.skipped = !out.isGroupData
                return out
            }
            if svc == Self.svcChannelKey {
                if let groupID { await acceptChannelKeys(content, item, groupID: groupID) }
                engine.forgetOpened(envelope)
                out.text = nil
                out.attachment = nil
                out.skipped = true
                return out
            }
            if svc == Self.svcCallKey {
                // Ключ кадров звонка (C-0071): в звонок; расшифрованное не храним — только память менеджера.
                if let key = Self.callKey(content, item, groupID: groupID) { callKeys?.receive(key) }
                engine.forgetOpened(envelope)
                out.text = nil
                out.attachment = nil
                out.skipped = true
                return out
            }
            let timer = svc == Self.svcTimer && groupID == nil ? content.dt.flatMap { $0 >= 0 ? $0 : nil } : nil
            out.text = nil
            out.attachment = nil
            out.disappearSet = timer
            // Голос или закрытие опроса (C-0070): мимо ленты, применяется к опросу в MessagesStore.
            out.pollAction = Self.pollAction(content, item, isGroup: groupID != nil)
            out.skipped = timer == nil
            return out
        }
        out.text = content.text
        out.senderName = content.name
        out.disappearS = content.dt.flatMap { $0 > 0 ? $0 : nil }
        // Стикер (C-0072): только стикер и эмодзи — вложение, превью, упоминания и опрос рядом с ним не берутся.
        if let sticker = content.sticker {
            out.text = sticker.emoji
            out.attachment = nil
            out.sticker = sticker
            return out
        }
        // SOS (C-0117) бывает только в личном чате; остального рядом с ним не берём.
        if groupID == nil, let sos = content.sos?.model, content.text?.isEmpty == false {
            out.attachment = nil
            out.sos = sos
            return out
        }
        // Отметка (C-0121) и геопозиция (C-0118): карточка и запасной текст, остального рядом не берём.
        let mark = content.arrival?.model
        let place = mark == nil ? content.location?.model : nil
        if mark != nil || place != nil, content.text?.isEmpty == false {
            out.attachment = nil
            out.arrivalMark = mark
            out.location = place
            if place != nil { located.append(envelope) }
            return out
        }
        if groupID != nil { out.poll = content.poll?.model }
        // Превью ссылки — только годное для текста; «картинка» — только если вложение есть (ADR-073).
        out.linkPreview = content.linkPreview?.received(text: content.text, hasAttachment: item.attachment != nil)
        if groupID != nil {
            let marks = ChatMention.valid(content.text, content.mentions)
            out.mentions = marks.isEmpty ? nil : marks.map { ChatMention(memberID: $0.memberID.lowercased(), offset: $0.offset, length: $0.length) }
        }
        if let key = content.attachment, key.id == item.attachment?.id { unlock(&out.attachment, key) }
        // Кружок — только квадратное видео (e2e.md § «Видеокружок»).
        if content.videoNote == true, let a = out.attachment, a.kind == .video, (a.width ?? 0) > 0, a.width == a.height {
            out.attachment?.videoNote = true
        }
        // Свой стикер (C-0126): только картинка с прозрачностью; подпись и превью рядом с ним не показываются.
        if let emoji = content.stickerEmoji, ChatSticker.validEmoji(emoji), out.attachment?.attachment.canBeSticker == true {
            out.attachment?.stickerEmoji = emoji
            out.text = nil
            out.linkPreview = nil
        }
        return out
    }

    /// Изменение альбома (C-0116): копия фото — только с картинкой и её ключом, остальные действия — только без файла.
    private func openAlbum(_ content: E2eContent, _ item: MessageFeedItem, _ out: inout MessageFeedItem) {
        let key = content.attachment.flatMap { $0.id == item.attachment?.id && item.attachment?.kind == .image ? $0 : nil }
        guard (item.attachment != nil) == (key != nil), let change = content.alb?.complete(hasFile: key != nil) else { return }
        out.alb = change
        guard let key else { return }
        out.attachment = item.attachment
        unlock(&out.attachment, key)
    }

    // MARK: - Вложения

    /// Запоминает ключ файла и возвращает вложению настоящие тип, имя и размер.
    private func unlock(_ attachment: inout MessageFeedAttachment?, _ key: E2eAttachmentKey) {
        storeKey(key)
        attachment?.mime = key.mime
        attachment?.name = key.name
        attachment?.size = key.size
    }

    /// Создаёт вложение: файл уйдёт шифротекстом, ключ — в конверте сообщения.
    func createAttachment(_ upload: AttachmentUpload) async throws -> AttachmentSlot {
        // Группа (C-0051) — всегда шифрованное; личный чат — если у собеседника есть ключи.
        let seal = GroupChat.isGroup(upload.contactID) ? await engine.ready() : await engine.canSeal(contactID: upload.contactID)
        guard seal else { return try await inner.createAttachment(upload) }
        let plain = upload.attachment
        let parts = max(1, (plain.size + Self.chunk - 1) / Self.chunk)
        var hidden = plain
        hidden.mime = "application/octet-stream"
        hidden.name = nil
        hidden.size = plain.size + parts * 16
        var request = AttachmentUpload(contactID: upload.contactID, attachment: hidden)
        request.encrypted = true
        let slot = try await inner.createAttachment(request)
        let key = SymmetricKey(size: .bits256).withUnsafeBytes { Data($0) }
        storeKey(E2eAttachmentKey(id: slot.id, key: key.base64EncodedString(), mime: plain.mime, name: plain.name,
                                  size: plain.size, chunk: Self.chunk))
        return AttachmentSlot(id: slot.id, partBytes: Self.chunk)
    }

    /// Отправляет часть файла: с ключом вложения — шифрует, без ключа — как есть.
    func uploadAttachmentPart(id: String, index: Int, data: Data) async throws -> Bool {
        guard let key = attachmentKey(id), let secret = Data(base64Encoded: key.key) else {
            return try await inner.uploadAttachmentPart(id: id, index: index, data: data)
        }
        return try await inner.uploadAttachmentPart(id: id, index: index, data: try Self.seal(secret, index, data))
    }

    /// Скачивает вложение: с ключом вложения — расшифровывает, без ключа — как есть.
    func downloadAttachment(id: String) async throws -> Data {
        let data = try await inner.downloadAttachment(id: id)
        guard let key = attachmentKey(id) else { return data }
        guard let plain = Self.open(data, key) else {
            AppLog.shared.note(.talk, "e2e: вложение не расшифровано")
            throw MessageFailure.server(code: "bad_attachment", status: 200)
        }
        return plain
    }

    /// Часть `index`: AES-256-GCM, nonce — 8 нулевых байт и номер части (big-endian), тег — в конце.
    static func seal(_ key: Data, _ index: Int, _ data: Data) throws -> Data {
        let box = try AES.GCM.seal(data, using: SymmetricKey(data: key), nonce: try nonce(index))
        return box.ciphertext + box.tag
    }

    /// Файл по частям `chunk + 16`; размер не сошёлся или часть испорчена — nil.
    static func open(_ data: Data, _ key: E2eAttachmentKey) -> Data? {
        guard let secret = Data(base64Encoded: key.key) else { return nil }
        let step = key.chunk + 16
        var out = Data()
        var offset = data.startIndex
        var index = 0
        while offset < data.endIndex {
            let end = min(data.endIndex, offset + step)
            let part = data[offset..<end]
            guard part.count > 16, let box = try? AES.GCM.SealedBox(nonce: nonce(index), ciphertext: part.dropLast(16),
                                                                    tag: part.suffix(16)),
                  let plain = try? AES.GCM.open(box, using: SymmetricKey(data: secret)) else { return nil }
            out.append(plain)
            offset = end
            index += 1
        }
        return out.count == key.size ? out : nil
    }

    /// Nonce части: 8 нулевых байт и номер части big-endian — одинаково на всех платформах.
    private static func nonce(_ index: Int) throws -> AES.GCM.Nonce {
        var bytes = Data(count: 8)
        withUnsafeBytes(of: UInt32(index).bigEndian) { bytes.append(contentsOf: $0) }
        return try AES.GCM.Nonce(data: bytes)
    }

    /// Ключ вложения из Keychain; nil — вложение шифруется без ключа (открыто).
    private func attachmentKey(_ id: String) -> E2eAttachmentKey? {
        secure.string(for: "e2e.att.\(id)").flatMap { try? JSONDecoder().decode(E2eAttachmentKey.self, from: Data($0.utf8)) }
    }

    /// Кладёт ключ вложения в Keychain под ключом `e2e.att.<номер>`.
    private func storeKey(_ key: E2eAttachmentKey) {
        if let data = try? JSONEncoder().encode(key), let text = String(data: data, encoding: .utf8) {
            secure.set(text, for: "e2e.att.\(key.id)")
        }
    }

    // MARK: - Остальное — как есть

    /// Квитанции — без шифрования, как у оборачиваемого сервера.
    func acknowledge(ids: [String], read: Bool, cursor: Int?) async throws {
        // Квитанция идёт после записи истории на диск — кэш точек можно стирать.
        forgetLocated()
        try await inner.acknowledge(ids: ids, read: read, cursor: cursor)
    }

    /// Удаление у всех — как у оборачиваемого сервера.
    func deleteForEveryone(id: String) async throws { try await inner.deleteForEveryone(id: id) }

    /// Реакция — как у оборачиваемого сервера.
    func react(id: String, emoji: String?) async throws { try await inner.react(id: id, emoji: emoji) }

    /// Закреп — как у оборачиваемого сервера.
    func pin(id: String, pinned: Bool) async throws { try await inner.pin(id: id, pinned: pinned) }

    /// Перенос отложенного (C-0069) — как у оборачиваемого сервера: конверты уже на сервере.
    func schedule(id: String, deliverAt: Date?) async throws -> SentMessage { try await inner.schedule(id: id, deliverAt: deliverAt) }

    /// Подтверждение вложения — как у оборачиваемого сервера.
    func confirmAttachment(id: String) async throws { try await inner.confirmAttachment(id: id) }

    /// Канал устройства — как у оборачиваемого сервера.
    func channelTicket() async throws -> DeviceChannelTicket { try await inner.channelTicket() }

    /// Настройки переписки — как у оборачиваемого сервера.
    func privacy() async throws -> MessagePrivacy { try await inner.privacy() }

    /// Изменение настроек переписки — как у оборачиваемого сервера.
    func setPrivacy(readReceipts: Bool?, lastSeen: Bool?) async throws -> MessagePrivacy {
        try await inner.setPrivacy(readReceipts: readReceipts, lastSeen: lastSeen)
    }
}
