//
//  ConfigKeys.swift
//  Inly · Конфиг сервера
//
//  Что делает: хранит открытые ключи подписи `GET /v1/config` (C-0010), зашитые в приложение.
//  Зачем: конфиг с адресами серверов принимается, только если подписан ключом отсюда, — подменить адреса по дороге
//  (DNS, прокси) нельзя. Два слота: текущий и запасной (смена ключа без потери старых сборок).
//  Связи: ConfigVerifier; `protocol/config-keys/README.md` (откуда ключ и как его сменить); Android — ConfigKeys.kt.
//

#if !os(watchOS)
import Foundation

/// Зашитые открытые ключи подписи конфига.
enum ConfigKeys {
    /// Текущий ключ: имя и base64 DER SubjectPublicKeyInfo (`protocol/config-keys/cfg-2026-1.pub`).
    private static let current = (id: "cfg-2026-1",
                                  key: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEAXN6fWTNN2sKtit5tjyy0utRAybp"
                                      + "vJH8/KiuhDUGQbNesXrwUTRZIxSmlFpF4kOQrzY7OTVIr7JXh1+9bKwlBg==")
    /// Запасной слот: пусто, пока запасной ключ не выпущен.
    private static let spare = (id: "", key: "")

    /// Ключи по `key_id`; пустой слот не входит.
    static var pinned: [String: String] {
        var keys = [current.id: current.key]
        if !spare.id.isEmpty, !spare.key.isEmpty { keys[spare.id] = spare.key }
        return keys
    }
}
#endif
