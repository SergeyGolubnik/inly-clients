//
//  ChannelCipher.swift
//  Inly · Каналы
//
//  Что делает: шифр поста канала (protocol/channels.md § «Посты и комментарии»): AES-256-GCM ключом эпохи, AAD —
//  UTF-8 `inly-ch1|<group_id>|<ep>|<client_id>`, тело — base64(nonce 12 ‖ шифротекст ‖ тег 16).
//  Зачем: пост шифруется один раз для всех подписчиков (ADR-080); AAD не даёт переставить тело в другой канал, эпоху
//  или пост. Формат общий с Android (ChannelCipher.kt; образец — в channels.md).
//  Связи: ChannelService, ChannelKeyStore.
//

import CryptoKit
import Foundation

/// AES-256-GCM поста канала.
enum ChannelCipher {
    /// Длина ключа эпохи, байт.
    static let keyBytes = 32

    /// Новый ключ эпохи: 32 случайных байта.
    static func newKey() -> Data { SymmetricKey(size: .bits256).withUnsafeBytes { Data($0) } }

    /// AAD поста.
    static func aad(_ groupID: String, _ ep: Int, _ clientID: String) -> Data { Data("inly-ch1|\(groupID)|\(ep)|\(clientID)".utf8) }

    /// Шифрует `plain` ключом `key`; nil — ключ не 32 байта.
    static func seal(_ key: Data, groupID: String, ep: Int, clientID: String, _ plain: Data, nonce: Data? = nil) -> String? {
        guard key.count == keyBytes else { return nil }
        let n = nonce.flatMap { try? AES.GCM.Nonce(data: $0) } ?? AES.GCM.Nonce()
        guard let box = try? AES.GCM.seal(plain, using: SymmetricKey(data: key), nonce: n,
                                          authenticating: aad(groupID, ep, clientID)), let combined = box.combined else { return nil }
        return combined.base64EncodedString()
    }

    /// Расшифровывает `body`; не тот ключ, чужой AAD, испорченное — nil.
    static func open(_ key: Data, groupID: String, ep: Int, clientID: String, _ body: String) -> Data? {
        guard key.count == keyBytes, let data = Data(base64Encoded: body), data.count >= 28,
              let box = try? AES.GCM.SealedBox(combined: data) else { return nil }
        return try? AES.GCM.open(box, using: SymmetricKey(data: key), authenticating: aad(groupID, ep, clientID))
    }
}
