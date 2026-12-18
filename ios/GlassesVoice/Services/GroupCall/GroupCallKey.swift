//
//  GroupCallKey.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: ключ кадров участника звонка (`svc: "call_key"`, group-calls.md § E2EE) и member_id из identity
//  участника комнаты.
//  Зачем: экраны, пуши и менеджер говорят на одних типах; поля и смысл — как GroupCallModels.kt на Android.
//  Связи: GroupCallKeyRing, GroupCallKeyChannel, SealedMessagesBackend (`call_key`), GroupCallManager.
//

import Foundation

/// Ключ кадров участника звонка (`svc: "call_key"`).
struct GroupCallKey: Equatable, Sendable {
    /// Группа.
    let groupID: String
    /// Звонок.
    let callID: String
    /// Участник-отправитель (member_id).
    let fromMember: String
    /// Identity LiveKit `<member_id>:<порядковый номер телефона в комнате>`.
    let identity: String
    /// 32 байта ключа.
    let key: Data
    /// Индекс в кольце 0…15.
    let index: Int

    /// Материал для `BaseKeyProvider.setKey(key:)`: строка base64 ровно как в `k` (так же на Android — один ключ на обеих).
    var material: String { key.base64EncodedString() }
}

/// member_id до двоеточия в identity LiveKit, нижний регистр.
func groupCallMember(_ identity: String) -> String {
    String(identity.split(separator: ":", maxSplits: 1).first ?? Substring(identity)).lowercased()
}
