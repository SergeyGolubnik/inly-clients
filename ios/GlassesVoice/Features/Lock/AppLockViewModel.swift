//
//  AppLockViewModel.swift
//  Inly · Блокировка
//
//  Что делает: ввод кода на экране блокировки: копит 4 цифры, проверяет, показывает «неверный код» и отсчёт паузы;
//  Face ID / Touch ID по кнопке и сам при показе.
//  Зачем: C-0047, ADR-066 — правила проверки в AppLock, здесь только ввод и отсчёт.
//  Связи: AppLock, BiometricGate; экран — AppLockScreen. Аналог на Android — AppLockViewModel.kt.
//

import Foundation
import Observation

/// ViewModel экрана блокировки.
@MainActor
@Observable
final class AppLockViewModel {
    /// Введённые цифры.
    private(set) var entered = ""
    /// Сообщение под точками.
    private(set) var message: PinMessage?
    /// Идёт проверка.
    private(set) var isChecking = false

    /// Блокировка приложения.
    @ObservationIgnored private let lock: AppLock
    /// Face ID уже предлагался сам: после отказа не спрашивать по кругу.
    @ObservationIgnored private var didAutoPrompt = false
    /// Отсчёт паузы.
    @ObservationIgnored private var countdown: Task<Void, Never>?

    /// ViewModel над блокировкой.
    init(lock: AppLock) {
        self.lock = lock
        if let until = lock.pausedUntil { startCountdown(until) }
    }

    /// Клавиатура принимает нажатия.
    var isEnabled: Bool {
        if case .paused = message { return false }
        return !isChecking
    }

    /// Показывать кнопку Face ID / Touch ID.
    var showsBiometric: Bool { lock.isBiometricEnabled && BiometricGate.isAvailable }

    /// Нажата цифра.
    func digit(_ digit: Character) {
        guard isEnabled, entered.count < AppLock.pinLength else { return }
        entered.append(digit)
        message = nil
        if entered.count == AppLock.pinLength { check(entered) }
    }

    /// «Стереть».
    func delete() {
        if !entered.isEmpty { entered.removeLast() }
    }

    /// Face ID / Touch ID.
    func biometric() {
        guard showsBiometric else { return }
        Task {
            if await BiometricGate.authenticate(reason: L10n.Lock.biometricReason) { lock.unlockWithBiometric() }
        }
    }

    /// Face ID / Touch ID сам при показе — один раз на экран.
    func autoBiometric() {
        guard !didAutoPrompt else { return }
        didAutoPrompt = true
        biometric()
    }

    /// Проверяет код.
    private func check(_ pin: String) {
        isChecking = true
        Task {
            // Итог проверки.
            let result = await lock.check(pin)
            isChecking = false
            entered = ""
            switch result {
            case .ok: message = nil
            case let .wrong(left): message = .wrong(attemptsLeft: left)
            case let .paused(until): startCountdown(until)
            }
        }
    }

    /// Показывает «повторите через N с» до `until`.
    private func startCountdown(_ until: Date) {
        countdown?.cancel()
        countdown = Task { [weak self] in
            while !Task.isCancelled {
                // Секунд до конца паузы.
                let left = Int(ceil(until.timeIntervalSinceNow))
                guard left > 0 else { break }
                self?.message = .paused(seconds: left)
                try? await Task.sleep(for: .seconds(1))
            }
            self?.message = nil
        }
    }
}
