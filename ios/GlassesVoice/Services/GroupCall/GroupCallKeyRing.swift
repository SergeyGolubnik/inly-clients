//
//  GroupCallKeyRing.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: ключи кадров одного звонка — мой текущий (32 случайных байта, индекс 0…15) и пришедшие от участников;
//  правила приёма и смены (protocol/group-calls.md § E2EE).
//  Зачем: правила без LiveKit — проверяются юнит-тестами; так же, как GroupCallKeyRing.kt на Android.
//  Связи: GroupCallManager (владелец), GroupCallKey.
//

import Foundation
import Security

/// Ключи одного звонка.
@MainActor
final class GroupCallKeyRing {
    /// Рассылка после изменения состава. При смене ключа индекс переключается даже в пустой комнате.
    struct Distribution {
        /// Текущий ключ.
        let key: GroupCallKey
        /// Только подтверждённые обоими источниками участники.
        let members: [String]
        /// При входе у прежнего member_id может быть новая связка libsignal.
        let newcomers: Set<String>
        /// Переключить шифрование до рассылки.
        let rotated: Bool
    }

    /// Размер кольца ключей LiveKit.
    static let ring = 16
    /// Длина ключа, байт.
    static let keyBytes = 32

    /// Группа.
    let groupID: String
    /// Звонок.
    let callID: String
    /// Моя identity LiveKit. Номер подключения не определяет адрес libsignal.
    let identity: String
    /// Источник случайных байтов (тесты подменяют).
    private let random: (Int) -> Data
    /// Мой текущий ключ.
    private(set) var mine: GroupCallKey!
    /// Чужие ключи: identity → индекс → ключ.
    private var theirs: [String: [Int: GroupCallKey]] = [:]
    /// Подтверждённые сервером полные identity, включая номер входа.
    private var admitted: Set<String> = []
    /// Полные identity LiveKit. События двух телефонов могут перекрываться.
    private var connected: Set<String> = []
    /// Номера старых телефонов в этой комнате не используются повторно (C-0081).
    private var latestPhone: [String: Int] = [:]
    /// Участники, чей выход уже виден в Inly. Их ключи игнорируем до ухода из SDK или нового подтверждения.
    private var awaitingRoomExit: Set<String> = []
    /// Кому уже выдавался ключ и кто остаётся в звонке.
    private var recipients: Set<String> = []
    /// Входы, для которых проверку связки ещё не подтвердила успешная отправка текущего ключа.
    private var pendingChecks: Set<String> = []

    /// Кольцо звонка с моим ключом индекса 0.
    init(groupID: String, callID: String, identity: String, random: @escaping (Int) -> Data = GroupCallKeyRing.secureBytes) {
        self.groupID = groupID
        self.callID = callID
        self.identity = identity
        self.random = random
        mine = fresh(0)
    }

    /// Ключ участника принят: тот же звонок и не мой; false — чужой звонок или мой собственный.
    func accept(_ key: GroupCallKey) -> Bool {
        guard key.groupID == groupID, key.callID == callID, key.identity != identity,
              !awaitingRoomExit.contains(key.identity), !retired(key.identity) else { return false }
        theirs[key.identity, default: [:]][key.index] = key
        return true
    }

    /// Все известные ключи участников (применить к новой комнате).
    func known() -> [GroupCallKey] { theirs.values.flatMap(\.values) }

    /// Есть ли ключ у участника.
    func has(_ identity: String) -> Bool { !(theirs[identity]?.isEmpty ?? true) }

    /// Участник вышел: его ключи больше не нужны.
    func forget(_ identity: String) { theirs[identity] = nil }

    /// Только свежий ответ проверки может расширить допуск. Поздние кадры могут его лишь сузить.
    @discardableResult
    func serverMembers(_ identities: [String], refreshed: Bool) -> Distribution? {
        let eligible = Set(identities).subtracting([identity])
        admitted = refreshed ? eligible : admitted.intersection(eligible)
        // Запоздалый кадр мог убрать всё ещё идущий звонок. Только GET после кадра может его подтвердить.
        if refreshed { awaitingRoomExit.subtract(eligible) }
        return reconcile(fromServer: true)
    }

    /// При подключении получаем снимок, затем добавляем только вошедших по событию LiveKit.
    func joined(_ identities: [String]) -> Distribution? {
        let me = groupCallMember(identity)
        // Сначала отфильтровать весь снимок по предыдущему состоянию. Порядок :2 и :1 в нём не важен.
        let arrivals = identities.filter { groupCallMember($0) != me && !retired($0) }
        for id in arrivals {
            let member = groupCallMember(id)
            latestPhone[member] = max(latestPhone[member] ?? 0, phoneOrdinal(id))
            connected.insert(id)
        }
        theirs = theirs.filter { !retired($0.key) }
        return reconcile(fromServer: false)
    }

    /// Порядковый номер телефона в комнате, без связи с адресом libsignal.
    private func phoneOrdinal(_ identity: String) -> Int {
        Int(identity.split(separator: ":").last ?? "") ?? 0
    }

    /// Запоздалое событие предыдущего телефона не меняет допуск нового.
    private func retired(_ identity: String) -> Bool {
        phoneOrdinal(identity) < (latestPhone[groupCallMember(identity)] ?? 0)
    }

    /// Учитываем выход независимо от того, успел ли SDK убрать участника из снимка комнаты.
    func left(_ identity: String) -> Distribution? {
        forget(identity)
        admitted.remove(identity)
        guard connected.remove(identity) != nil else { return nil }
        awaitingRoomExit.remove(identity)
        return reconcile(fromServer: false)
    }

    /// Выбывшему меняем ключ однажды, по первому из двух сигналов. Пока другой источник не подтвердил
    /// выход, даже быстрый новый вход с тем же member_id нельзя спутать с прежним подключением.
    private func reconcile(fromServer: Bool) -> Distribution? {
        // Пока видны оба телефона одного участника, не выдаём ему ключ.
        let next = Set(Dictionary(grouping: connected, by: groupCallMember).compactMap { member, entries -> String? in
            guard entries.count == 1, let id = entries.first, admitted.contains(id),
                  !retired(id), !awaitingRoomExit.contains(id) else { return nil }
            return member
        })
        let departed = recipients.subtracting(next)
        let newcomers = next.subtracting(recipients)
        recipients = next
        pendingChecks.formIntersection(next)
        pendingChecks.formUnion(newcomers)
        if !departed.isEmpty {
            if fromServer {
                awaitingRoomExit.formUnion(connected.filter { departed.contains(groupCallMember($0)) })
                // Ключ нового телефона мог прийти до события его входа в комнату.
                theirs = theirs.filter { !awaitingRoomExit.contains($0.key) }
            }
            return Distribution(key: rotate(), members: next.sorted(), newcomers: pendingChecks, rotated: true)
        }
        guard !newcomers.isEmpty else { return nil }
        return Distribution(key: mine, members: newcomers.sorted(), newcomers: newcomers, rotated: false)
    }

    /// Смена ключа может опередить отправку новичку. Устаревший ответ не отменяет проверку при смене.
    func sent(_ change: Distribution) {
        if change.key == mine { pendingChecks.subtract(change.newcomers) }
    }

    /// Новый мой ключ со следующим индексом (кольцо 0…15).
    @discardableResult
    func rotate() -> GroupCallKey {
        mine = fresh((mine.index + 1) % Self.ring)
        return mine
    }

    /// Ключ с новыми байтами.
    private func fresh(_ index: Int) -> GroupCallKey {
        GroupCallKey(groupID: groupID, callID: callID, fromMember: groupCallMember(identity), identity: identity,
                     key: random(Self.keyBytes), index: index)
    }

    /// Криптостойкие байты.
    nonisolated static func secureBytes(_ count: Int) -> Data {
        var bytes = [UInt8](repeating: 0, count: count)
        _ = SecRandomCopyBytes(kSecRandomDefault, count, &bytes)
        return Data(bytes)
    }
}
