//
//  GroupCallKeyChannel.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: канал ключей кадров звонка между менеджером звонков и шифрованными сообщениями: входящие `call_key` из
//  ленты — менеджеру, исходящие — отправителю (SealedMessagesBackend шлёт тихое адресное сервисное группы).
//  Зачем: менеджер не знает о libsignal и ленте, лента — о LiveKit (как GroupCallKeyChannel.kt на Android).
//  Связи: SealedMessagesBackend (`callKeys`), GroupCallManager.
//

import Foundation

/// Канал ключей кадров.
@MainActor
final class GroupCallKeyChannel {
    /// Получатель пришедших ключей (менеджер звонков).
    var onKey: ((GroupCallKey) -> Void)?
    /// Отправка ключа с указанием вошедших участников для проверки их связок.
    var sender: ((GroupCallKeyRing.Distribution) async -> Bool)?

    /// Ключ пришёл в ленте.
    func receive(_ key: GroupCallKey) { onKey?(key) }

    /// Разослать ключ участникам; false — не ушёл (нет отправителя или ошибка сервера).
    func send(_ change: GroupCallKeyRing.Distribution) async -> Bool {
        guard let sender, !change.members.isEmpty else { return false }
        return await sender(change)
    }
}
