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
    /// Размер кольца ключей LiveKit.
    static let ring = 16
    /// Длина ключа, байт.
    static let keyBytes = 32
    /// Через сколько после рассылки нового ключа переключать на него шифрование (получатели успевают положить его).
    static let switchDelay: Duration = .seconds(1)

    /// Группа.
    let groupID: String
    /// Звонок.
    let callID: String
    /// Моя identity `<member_id>:<device_no>`.
    let identity: String
    /// Источник случайных байтов (тесты подменяют).
    private let random: (Int) -> Data
    /// Мой текущий ключ.
    private(set) var mine: GroupCallKey!
    /// Чужие ключи: identity → индекс → ключ.
    private var theirs: [String: [Int: GroupCallKey]] = [:]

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
        guard key.callID == callID, key.identity != identity else { return false }
        theirs[key.identity, default: [:]][key.index] = key
        return true
    }

    /// Все известные ключи участников (применить к новой комнате).
    func known() -> [GroupCallKey] { theirs.values.flatMap(\.values) }

    /// Есть ли ключ у участника.
    func has(_ identity: String) -> Bool { !(theirs[identity]?.isEmpty ?? true) }

    /// Участник вышел: его ключи больше не нужны.
    func forget(_ identity: String) { theirs[identity] = nil }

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

    /// Кому слать ключ: member_id всех identity, кроме моего member_id, без повторов.
    nonisolated static func recipients(_ identities: [String], me: String) -> [String] {
        let mine = groupCallMember(me)
        var out: [String] = []
        for member in identities.map(groupCallMember) where member != mine && !out.contains(member) { out.append(member) }
        return out
    }
}
