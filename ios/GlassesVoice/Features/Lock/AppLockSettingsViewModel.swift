//
//  AppLockSettingsViewModel.swift
//  Inly · Блокировка: Настройки
//
//  Что делает: раздел «Блокировка»: включение кода (новый → повтор), смена (текущий → новый → повтор), выключение
//  (текущий), Face ID / Touch ID и время автоблокировки.
//  Зачем: C-0047, ADR-066 — выключить или сменить код можно только зная текущий.
//  Связи: AppLock, BiometricGate; вид — SettingsLockSection. Аналог на Android — AppLockSettingsViewModel.kt.
//

import Foundation
import Observation

/// Открытый ввод кода в Настройках.
struct PinFlow: Equatable, Identifiable {
    /// Цель.
    enum Goal { case enable, change, disable }
    /// Шаг.
    enum Step { case current, new, repeated }

    /// Цель.
    let goal: Goal
    /// Шаг.
    var step: Step
    /// Введённые цифры шага.
    var entered = ""
    /// Новый код до повтора.
    var firstPin = ""
    /// Сообщение под точками.
    var message: PinMessage?
    /// Идёт проверка или запись.
    var isBusy = false

    /// Один открытый ввод за раз.
    var id: String { "pin" }

    /// Заголовок шага.
    var title: String {
        switch step {
        case .current: L10n.Lock.titleCurrent
        case .new: L10n.Lock.titleNew
        case .repeated: L10n.Lock.titleRepeat
        }
    }
}

/// ViewModel раздела «Блокировка».
@MainActor
@Observable
final class AppLockSettingsViewModel {
    /// Открытый ввод кода.
    var flow: PinFlow?
    /// Есть Face ID / Touch ID.
    private(set) var isBiometricAvailable = BiometricGate.isAvailable

    /// Блокировка приложения.
    @ObservationIgnored let lock: AppLock

    /// ViewModel над блокировкой.
    init(lock: AppLock) {
        self.lock = lock
    }

    /// Раздел снова на виду.
    func appear() {
        isBiometricAvailable = BiometricGate.isAvailable
    }

    /// Привязка выключателя «Код-пароль»: переключение открывает ввод кода.
    func passcodeChanged(_ enabled: Bool) {
        flow = enabled ? PinFlow(goal: .enable, step: .new) : PinFlow(goal: .disable, step: .current)
    }

    /// «Сменить код-пароль».
    func changePasscode() {
        flow = PinFlow(goal: .change, step: .current)
    }

    /// Цифра в открытом вводе.
    func digit(_ digit: Character) {
        guard var state = flow, !state.isBusy, state.entered.count < AppLock.pinLength else { return }
        state.entered.append(digit)
        state.message = nil
        flow = state
        if state.entered.count == AppLock.pinLength { complete(state) }
    }

    /// «Стереть» в открытом вводе.
    func delete() {
        if flow?.entered.isEmpty == false { flow?.entered.removeLast() }
    }

    /// Шаг введён целиком.
    private func complete(_ state: PinFlow) {
        // Следующее состояние.
        var next = state
        switch state.step {
        case .current:
            checkCurrent(state)
        case .new:
            next.step = .repeated
            next.firstPin = state.entered
            next.entered = ""
            flow = next
        case .repeated:
            if state.entered == state.firstPin {
                save(state)
            } else {
                flow = PinFlow(goal: state.goal, step: .new, message: .mismatch)
            }
        }
    }

    /// Проверяет текущий код.
    private func checkCurrent(_ state: PinFlow) {
        flow?.isBusy = true
        Task {
            // Следующее состояние.
            var next = state
            next.entered = ""
            switch await lock.check(state.entered) {
            case .ok:
                if state.goal == .disable {
                    lock.disable()
                    flow = nil
                    return
                }
                next.step = .new
            case let .wrong(left):
                next.message = .wrong(attemptsLeft: left)
            case let .paused(until):
                next.message = .paused(seconds: max(1, Int(ceil(until.timeIntervalSinceNow))))
            }
            flow = next
        }
    }

    /// Записывает новый код.
    private func save(_ state: PinFlow) {
        flow?.isBusy = true
        Task {
            await lock.setPin(state.entered)
            flow = nil
        }
    }
}
