//
//  RecoveryKeys.swift
//  Inly · Резервная фраза
//
//  Что делает: ключи резервной фразы для сервера (protocol/recovery.md): поиск, секрет и его хэш.
//  Зачем: сервер получает только recovery_id и verifier, секрет — лишь при восстановлении.
//  Связи: выводит RecoveryPhrase.keys; шлёт BackendSessionClient+Recovery. Аналог на Android — RecoveryKeys.kt.
//

import Foundation

/// Ключи фразы для сервера, base64url без `=`.
struct RecoveryKeys: Equatable {
    /// HKDF(E, "id", 16) — по нему сервер находит учётную запись.
    let recoveryID: String
    /// HKDF(E, "auth", 32) — секрет восстановления.
    let recoveryAuth: String
    /// SHA-256(recoveryAuth) — хранит сервер.
    let verifier: String
}
