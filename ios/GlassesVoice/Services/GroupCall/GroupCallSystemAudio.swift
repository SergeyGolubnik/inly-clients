//
//  GroupCallSystemAudio.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: хранит события CallKit одной попытки входа до готовности комнаты.
//  Зачем: didActivate может опередить и ответ на системный запрос, и билет Inly.
//  Связи: GroupCallRinger, GroupCallManager (C-0085, ADR-085).
//

import Foundation

/// Одна системная попытка, даже при повторном входе в ту же комнату.
@MainActor
final class GroupCallSystemAudio {
    /// UUID CallKit, не обязательно совпадает с номером комнаты.
    let id: UUID
    /// Последнее состояние сессии, полученное от CallKit.
    private(set) var active = false
    /// После отбоя ни поздний допуск, ни системное событие не запускают звук.
    private(set) var ended = false
    /// Выбор пользователя до первой публикации, включая системное отключение звука.
    var microphoneRequested = true
    /// Управление движком доступно только после свежей проверки Inly.
    private var update: ((Bool) -> Void)?

    /// Зарезервировать попытку до обращения к CallKit.
    init(id: UUID) { self.id = id }

    /// Применить раннюю активацию, если её ещё не отменила система.
    func ready(_ update: @escaping (Bool) -> Void) {
        guard !ended, self.update == nil else { return }
        self.update = update
        if active { update(true) }
    }

    /// Повторное уведомление не должно повторно включать микрофон.
    func setActive(_ value: Bool) {
        guard !ended, active != value else { return }
        active = value
        update?(value)
    }

    /// Остановить звук сразу, даже если didDeactivate придёт после завершения.
    func end() {
        setActive(false)
        ended = true
        update = nil
    }
}
