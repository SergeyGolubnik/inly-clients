//
//  GroupsService.swift
//  Inly · Группы
//
//  Что делает: мои группы с участниками (диск → память → сервер) и действия экранов (C-0051): создание, название,
//  «без звука», фото, состав, роли, выход, ссылка и заявки, жалобы. Шифрованию отдаёт получателей группы и адрес
//  отправителя (protocol/groups.md, ADR-071). Сообщения группы идут обычным MessagesService с ключом чата `g:<id>`.
//  Зачем: отправка и расшифровка в группе знают, кому шифровать и чей конверт, без запроса на каждое сообщение;
//  список групп виден сразу после запуска, без сети.
//  Связи: GroupsBackend, E2eEngine (копия жалобы); пользуется SealedMessagesBackend; аналог на Android — GroupDirectory.kt.
//

import Combine
import Foundation
import Observation

/// Группы.
@MainActor
@Observable
final class GroupsService {
    /// Мои группы (по времени создания).
    private(set) var groups: [GroupEntry] = []

    /// Сервер групп.
    @ObservationIgnored private let backend: GroupsBackend
    /// Шифрование копии жалобы; nil — без жалоб.
    @ObservationIgnored private let engine: E2eEngine?
    /// Снимок на диске; nil — только память (тесты, превью).
    @ObservationIgnored private let fileURL: URL?
    /// id для `client_id`.
    @ObservationIgnored private let newID: () -> String
    /// Таймер исчезающих группы сменился (C-0068): контейнер пишет строку в ленту группы.
    @ObservationIgnored var onTimerChanged: ((GroupTimerChange) -> Void)?
    /// Убрать ссылку на покинутую группу с вкладки чатов.
    @ObservationIgnored var onGroupRemoved: ((String) -> Void)?
    /// Исключение или вступление: сведения о звонке из предыдущего членства устарели.
    @ObservationIgnored var onMembershipChanged: ((String, Bool) -> Void)?
    /// Даже при прежнем составе группы могли измениться заявки. nil — обновлён весь каталог.
    private let refreshed = PassthroughSubject<String?, Never>()
    /// Очерёдность чтений каталога и отдельных групп. Поздний GET не возвращает отозванные права.
    @ObservationIgnored private var revision = 0
    /// Последнее чтение всего каталога.
    @ObservationIgnored private var listRevision = 0
    /// Более свежие чтения и локальные удаления отдельных групп.
    @ObservationIgnored private var groupRevisions: [String: Int] = [:]

    /// Обновления одной группы, пока открыт лист управления.
    func observeRefresh(_ groupID: String, _ action: @escaping () -> Void) -> AnyCancellable {
        refreshed.filter { $0 == nil || $0 == groupID }.sink { _ in action() }
    }

    /// Запоминает сервер, движок и файл снимка; снимок читается сразу.
    init(backend: GroupsBackend, engine: E2eEngine?, fileURL: URL?, newID: @escaping () -> String = { UUID().uuidString.lowercased() }) {
        self.backend = backend
        self.engine = engine
        self.fileURL = fileURL
        self.newID = newID
        groups = Self.load(fileURL)
    }

    /// Снимок в папке приложения.
    static func defaultFileURL() -> URL? {
        FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first?
            .appendingPathComponent("groups.json")
    }

    // MARK: - Для шифрования

    /// Группа из памяти; нет — с сервера.
    func entry(_ groupID: String) async -> GroupEntry? {
        if let known = find(groupID) { return known }
        _ = try? await refresh(groupID)
        return find(groupID)
    }

    /// Получатели сообщения группы: все участники, кроме меня; nil — группы нет.
    func recipients(_ groupID: String) async -> [GroupRecipient]? {
        await entry(groupID)?.members.filter { !$0.me }.map { GroupRecipient(memberID: $0.memberID, contactID: $0.contactID) }
    }

    /// Адрес libsignal отправителя; участника не знаем — перечитать группу (новый участник).
    func senderAddress(_ groupID: String, _ memberID: String) async -> String? {
        var known = find(groupID)?.member(memberID)
        if known == nil {
            _ = try? await refresh(groupID)
            known = find(groupID)?.member(memberID)
        }
        return known.map { GroupRecipient(memberID: $0.memberID, contactID: $0.contactID).address(groupID) }
    }

    /// Группа в памяти.
    func find(_ groupID: String) -> GroupEntry? { groups.first { $0.group.id == groupID } }

    /// Таймер исчезающих группы из памяти, секунды; группы нет — `0` (C-0068).
    func timer(_ groupID: String) -> Int { find(groupID)?.group.disappearTimer ?? 0 }

    // MARK: - Список

    /// Перечитать все группы с сервера.
    func refresh() async throws {
        revision += 1
        let request = revision
        listRevision = request
        let ids = try await backend.list()
        var entries: [GroupEntry] = []
        for id in ids {
            guard listRevision == request else { return }
            do {
                entries.append(try await backend.get(id))
            } catch GroupFailure.network {
                // Список подтвердил членство. Обрыв при чтении состава не означает исключение.
                if let known = find(id) { entries.append(known) }
            } catch {
                // Явный отказ важнее списка. Снимок этой группы больше недоступен.
                continue
            }
        }
        try Task.checkCancellation()
        guard listRevision == request else { return }
        // Перечитанное по group_changed после старта списка уже актуальнее снимка списка.
        groupRevisions = groupRevisions.filter { $0.value > request }
        publish(entries.filter { groupRevisions[$0.group.id] == nil } + groups.filter { groupRevisions[$0.group.id] != nil })
    }

    /// Перечитать одну группу (кадр group_changed); меня в ней нет — убрать из списка (история остаётся).
    func refresh(_ groupID: String) async throws {
        revision += 1
        let request = revision
        groupRevisions[groupID] = request
        do {
            let fresh = try await backend.get(groupID)
            guard groupRevisions[groupID] == request else { return }
            publish(groups.filter { $0.group.id != groupID } + [fresh], changed: groupID)
        } catch GroupFailure.notFound {
            guard groupRevisions[groupID] == request else { return }
            publish(groups.filter { $0.group.id != groupID }, changed: groupID)
            throw GroupFailure.notFound
        }
    }

    // MARK: - Действия

    /// Создать группу с моими контактами. → id группы.
    func create(title: String, contactIDs: [String]) async throws -> String {
        try await create(title: title, contactIDs: contactIDs, kind: .group)
    }

    /// Создать канал с моими контактами. → id канала.
    func createChannel(title: String, contactIDs: [String]) async throws -> String {
        try await create(title: title, contactIDs: contactIDs, kind: .channel)
    }

    private func create(title: String, contactIDs: [String], kind: GroupKind) async throws -> String {
        var body: [String: Any] = ["client_id": newID(), "title": title, "member_contact_ids": contactIDs]
        if kind == .channel { body["kind"] = kind.rawValue }
        let o = try await backend.call("POST", "v1/groups", body)
        guard let id = ChatGroup(json: o["group"])?.id else { throw GroupFailure.other }
        try? await refresh(id)
        return id
    }

    /// Новое название.
    func rename(_ groupID: String, title: String) async throws { try await patch(groupID, ["title": title]) }

    /// Вступление по ссылке — с одобрением или нет.
    func setJoinApproval(_ groupID: String, _ approval: Bool) async throws { try await patch(groupID, ["join_approval": approval]) }

    /// Таймер исчезающих сообщений (C-0068; владелец и админ): `0`, 86400, 604800, 2592000 секунд.
    func setDisappear(_ groupID: String, seconds: Int) async throws { try await patch(groupID, ["disappear_s": seconds]) }

    /// Комментарии под постами канала (владелец и админ).
    func setComments(_ groupID: String, _ on: Bool) async throws { try await patch(groupID, ["comments": on]) }

    /// «Без звука» для меня.
    func setMuted(_ groupID: String, _ muted: Bool) async throws { try await patch(groupID, ["muted": muted]) }

    /// Фото группы (JPEG); nil — убрать.
    func setPhoto(_ groupID: String, jpeg: Data?) async throws {
        if let jpeg {
            _ = try await backend.call("PUT", "v1/groups/\(groupID)/photo", ["image": jpeg.base64EncodedString()])
        } else {
            _ = try await backend.call("DELETE", "v1/groups/\(groupID)/photo", nil)
        }
        try? await refresh(groupID)
    }

    /// Добавить моих контактов.
    func addMembers(_ groupID: String, contactIDs: [String]) async throws {
        _ = try await backend.call("POST", "v1/groups/\(groupID)/members", ["contact_ids": contactIDs])
        try? await refresh(groupID)
    }

    /// Удалить участника.
    func removeMember(_ groupID: String, memberID: String) async throws {
        _ = try await backend.call("DELETE", "v1/groups/\(groupID)/members/\(memberID)", nil)
        try? await refresh(groupID)
    }

    /// Выйти из группы.
    func leave(_ groupID: String) async throws {
        guard let me = find(groupID)?.group.myMemberID else { throw GroupFailure.notFound }
        _ = try await backend.call("DELETE", "v1/groups/\(groupID)/members/\(me)", nil)
        removeFromCatalog(groupID)
    }

    /// Роль участника; `.owner` — передать владение.
    func setRole(_ groupID: String, memberID: String, _ role: GroupRole) async throws {
        _ = try await backend.call("PATCH", "v1/groups/\(groupID)/members/\(memberID)", ["role": role.rawValue])
        try? await refresh(groupID)
    }

    /// Удалить группу (владелец).
    func delete(_ groupID: String) async throws {
        _ = try await backend.call("DELETE", "v1/groups/\(groupID)", nil)
        removeFromCatalog(groupID)
    }

    /// После подтверждённого выхода или удаления не применяем ответы предыдущих чтений.
    private func removeFromCatalog(_ groupID: String) {
        revision += 1
        groupRevisions[groupID] = revision
        publish(groups.filter { $0.group.id != groupID }, changed: groupID)
    }

    /// Новая ссылка `https://inly.chat/g/<код>` (прежняя гаснет).
    func createInvite(_ groupID: String) async throws -> String {
        let o = try await backend.call("POST", "v1/groups/\(groupID)/invite", [:])
        guard let url = o["url"] as? String else { throw GroupFailure.other }
        return url
    }

    /// Отозвать ссылку.
    func revokeInvite(_ groupID: String) async throws {
        _ = try await backend.call("DELETE", "v1/groups/\(groupID)/invite", nil)
    }

    /// Превью ссылки по коду.
    func invitePreview(code: String) async throws -> GroupInvitePreview {
        let o = try await backend.call("GET", "v1/groups/join/\(code)", nil)
        return GroupInvitePreview(groupID: (o["group_id"] as? String ?? "").lowercased(), title: o["title"] as? String ?? "",
                                  memberCount: (o["member_count"] as? NSNumber)?.intValue ?? 0,
                                  joinApproval: o["join_approval"] as? Bool ?? true, member: o["member"] as? Bool ?? false,
                                  kind: GroupKind(wire: o["kind"] as? String),
                                  subscriberCount: (o["subscriber_count"] as? NSNumber)?.intValue)
    }

    /// Вступить по коду ссылки.
    func join(code: String) async throws -> GroupJoin {
        let o = try await backend.call("POST", "v1/groups/join/\(code)", [:])
        if let id = ChatGroup(json: o["group"])?.id {
            try? await refresh(id)
            return .joined(groupID: id)
        }
        return .pending(groupID: (o["group_id"] as? String ?? "").lowercased())
    }

    /// Заявки (admin/owner).
    func requests(_ groupID: String) async throws -> [GroupJoinRequest] {
        let o = try await backend.call("GET", "v1/groups/\(groupID)/requests", nil)
        return (o["requests"] as? [[String: Any]] ?? []).compactMap { r in
            guard let id = r["id"] as? String else { return nil }
            return GroupJoinRequest(id: id.lowercased(), contactID: (r["contact_id"] as? String)?.lowercased(),
                                    createdAt: Date(timeIntervalSince1970: (r["created_at"] as? NSNumber)?.doubleValue ?? 0))
        }
    }

    /// Одобрить или отклонить заявку.
    func decide(_ groupID: String, requestID: String, approve: Bool) async throws {
        _ = try await backend.call("POST", "v1/groups/\(groupID)/requests/\(requestID)", ["approve": approve])
        try? await refresh(groupID)
    }

    /// Пожаловаться на сообщение: копию текста шифрую сам для владельца и админов (ADR-024, ADR-071 п.6).
    func report(_ groupID: String, messageID: String, text: String?, reason: String) async throws {
        guard let engine, let entry = await entry(groupID) else { throw GroupFailure.notFound }
        let admins = entry.members.filter { !$0.me && $0.role.canManage }
            .map { GroupRecipient(memberID: $0.memberID, contactID: $0.contactID) }
        let plain = try JSONEncoder().encode(E2eContent(text: text, group: groupID))
        // Копия — только владельцу и админам; свои другие устройства её не получают (сервер их не ждёт).
        guard let envelopes = await engine.sealGroup(groupID: groupID, admins, plain)?.filter({ $0.memberID != nil }) else {
            throw GroupFailure.network
        }
        _ = try await backend.call("POST", "v1/groups/\(groupID)/reports",
                                   ["message_id": messageID, "reason": reason, "envelopes": envelopes.map(\.json)])
    }

    /// Открытые жалобы (admin/owner) с расшифрованной копией.
    func reports(_ groupID: String) async throws -> [GroupReport] {
        let o = try await backend.call("GET", "v1/groups/\(groupID)/reports", nil)
        var out: [GroupReport] = []
        for case let r as [String: Any] in o["reports"] as? [Any] ?? [] {
            guard let id = r["id"] as? String, let message = r["message_id"] as? String,
                  let reporter = (r["reporter_member_id"] as? String)?.lowercased() else { continue }
            var text: String?
            if let envelope = E2eEnvelopeIn(json: r["envelope"]), let address = await senderAddress(groupID, reporter),
               let plain = engine?.open(contactID: address, outgoing: false, envelope) {
                text = (try? JSONDecoder().decode(E2eContent.self, from: plain))?.text
            }
            out.append(GroupReport(id: id.lowercased(), messageID: message.lowercased(),
                                   senderMemberID: (r["sender_member_id"] as? String)?.lowercased(), reporterMemberID: reporter,
                                   reason: r["reason"] as? String ?? "other", text: text))
        }
        return out
    }

    /// Разобрать жалобу: `delete` | `remove` | `dismiss`.
    func resolve(_ groupID: String, reportID: String, action: String) async throws {
        _ = try await backend.call("POST", "v1/groups/\(groupID)/reports/\(reportID)", ["action": action])
        try? await refresh(groupID)
    }

    // MARK: - Внутреннее

    /// PATCH группы и перечитать её.
    private func patch(_ groupID: String, _ body: [String: Any]) async throws {
        _ = try await backend.call("PATCH", "v1/groups/\(groupID)", body)
        try? await refresh(groupID)
    }

    /// Новый список — в память и на диск. Таймер исчезающих сменился (C-0068) — `onTimerChanged`: строка в ленте
    /// группы; группа, которую я ещё не знал, — только если таймер включён.
    private func publish(_ entries: [GroupEntry], changed: String? = nil) {
        let before = Dictionary(groups.map { ($0.group.id, $0.group.disappearTimer) }, uniquingKeysWith: { a, _ in a })
        groups = entries.sorted { $0.group.createdAt < $1.group.createdAt }
        let current = Set(groups.map(\.group.id))
        for id in current.symmetricDifference(before.keys) {
            onMembershipChanged?(id, current.contains(id))
            if !current.contains(id) { onGroupRemoved?(id) }
        }
        refreshed.send(changed)
        for group in groups.map(\.group) where group.disappearTimer != (before[group.id] ?? 0) {
            let mine = group.disappearBy != nil && group.disappearBy == group.myMemberID
            onTimerChanged?(GroupTimerChange(groupID: group.id, seconds: group.disappearTimer, byMemberID: group.disappearBy, mine: mine))
        }
        guard let fileURL, let data = try? JSONEncoder().encode(groups) else { return }
        try? FileManager.default.createDirectory(at: fileURL.deletingLastPathComponent(), withIntermediateDirectories: true)
        try? data.write(to: fileURL, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }

    /// Снимок с диска; нет или битый — пусто.
    private static func load(_ fileURL: URL?) -> [GroupEntry] {
        guard let fileURL, let data = try? Data(contentsOf: fileURL) else { return [] }
        return (try? JSONDecoder().decode([GroupEntry].self, from: data)) ?? []
    }
}
