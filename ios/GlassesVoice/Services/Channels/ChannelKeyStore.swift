//
//  ChannelKeyStore.swift
//  Inly · Каналы
//
//  Что делает: ключи эпох каналов устройства (channels.md § «Ключ канала»): канал → эпоха → 32 байта в Keychain (как
//  сеансы libsignal), список каналов с ключами — отдельной записью для пакета истории.
//  Зачем: новичок видит всю историю — нужны все эпохи; принятый ключ эпохи не заменяется (первый побеждает).
//  Связи: ChannelKeyChannel, ChannelService, пакет истории (`channel_keys`); как ChannelKeyStore.kt на Android.
//

import Foundation

/// Ключи эпох каналов поверх Keychain.
@MainActor
final class ChannelKeyStore {
    private let secure: SecureStoring
    /// Появился новый ключ (посты, ждавшие ключ, перечитываются).
    var onChange: (() -> Void)?

    init(secure: SecureStoring) { self.secure = secure }

    /// Все ключи канала: эпоха → ключ.
    func keys(_ groupID: String) -> [Int: Data] {
        guard let text = secure.string(for: Self.prefix + groupID.lowercased()),
              let raw = try? JSONDecoder().decode([String: String].self, from: Data(text.utf8)) else { return [:] }
        var out: [Int: Data] = [:]
        for (ep, k) in raw { if let e = Int(ep), let d = Data(base64Encoded: k) { out[e] = d } }
        return out
    }

    /// Ключ эпохи `ep` или nil.
    func key(_ groupID: String, _ ep: Int) -> Data? { keys(groupID)[ep] }

    /// Есть ли ключ эпохи.
    func has(_ groupID: String, _ ep: Int) -> Bool { key(groupID, ep) != nil }

    /// Каналы, для которых есть ключи.
    func groups() -> Set<String> {
        Set((secure.string(for: Self.index) ?? "").split(separator: ",").map { String($0) }.filter { !$0.isEmpty })
    }

    /// Добавляет ключи; известную эпоху не меняет, негодные пропускает. true — появилось новое.
    @discardableResult
    func put(_ groupID: String, _ keys: [Int: Data]) -> Bool {
        let id = groupID.lowercased()
        let known = self.keys(id)
        let fresh = keys.filter { $0.key >= 1 && $0.value.count == ChannelCipher.keyBytes && known[$0.key] == nil }
        guard !fresh.isEmpty else { return false }
        let all = known.merging(fresh) { a, _ in a }
        let raw = Dictionary(uniqueKeysWithValues: all.map { (String($0.key), $0.value.base64EncodedString()) })
        guard let data = try? JSONEncoder().encode(raw), let text = String(data: data, encoding: .utf8) else { return false }
        secure.set(text, for: Self.prefix + id)
        var index = groups()
        if !index.contains(id) {
            index.insert(id)
            secure.set(index.sorted().joined(separator: ","), for: Self.index)
        }
        onChange?()
        return true
    }

    /// Все ключи всех каналов для пакета истории: канал → эпоха → base64.
    func export() -> [String: [Int: String]] {
        var out: [String: [Int: String]] = [:]
        for id in groups() {
            let k = keys(id)
            if !k.isEmpty { out[id] = k.mapValues { $0.base64EncodedString() } }
        }
        return out
    }

    /// Ключи из пакета истории; кривые пропускаются.
    func importKeys(_ keys: [String: [Int: String]]) {
        for (id, eps) in keys { put(id, eps.compactMapValues { Data(base64Encoded: $0) }) }
    }

    private static let prefix = "channel_keys:"
    private static let index = "channel_keys"
}
