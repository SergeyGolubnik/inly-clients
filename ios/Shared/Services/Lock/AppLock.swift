//
//  AppLock.swift
//  Inly · Блокировка
//
//  Что делает: блокировка приложения кодом-паролем: хеш кода в Keychain, флаг и настройки в UserDefaults,
//  проверка с паузой после 5 неверных (30 с, дальше вдвое до 5 мин), блокировка при холодном старте и после ухода в
//  фон дольше автоблокировки.
//  Зачем: C-0047, ADR-066 — правила общие с Android (LocalAppLock.kt). Флаг «включено» живёт в UserDefaults:
//  Keychain переживает переустановку, а забытый код сбрасывается только ею.
//  Связи: AppContainer (создаёт), AppRootView (окно блокировки, фазы сцены), AppLockViewModel,
//  AppLockSettingsViewModel.
//

import Foundation
import Observation

/// Через сколько после ухода в фон приложение блокируется.
enum AppLockTimeout: String, CaseIterable, Identifiable {
    /// Сразу.
    case immediate
    /// Через минуту (по умолчанию).
    case minute = "1m"
    /// Через 5 минут.
    case fiveMinutes = "5m"
    /// Через час.
    case hour = "1h"

    /// Идентификатор для списков.
    var id: String { rawValue }
    /// Секунд в фоне до блокировки.
    var seconds: TimeInterval {
        switch self {
        case .immediate: 0
        case .minute: 60
        case .fiveMinutes: 300
        case .hour: 3_600
        }
    }
}

/// Итог проверки кода.
enum PinCheck: Equatable {
    /// Код верный: приложение разблокировано.
    case ok
    /// Код неверный; до паузы осталось столько попыток.
    case wrong(attemptsLeft: Int)
    /// Ввод на паузе до этого времени.
    case paused(until: Date)
}

/// Блокировка приложения кодом-паролем.
@MainActor
@Observable
final class AppLock {
    /// Длина кода.
    static let pinLength = 4
    /// Неверных попыток до паузы.
    static let maxAttempts = 5
    /// Первая пауза, с.
    private static let firstPause: TimeInterval = 30
    /// Самая долгая пауза, с.
    private static let maxPause: TimeInterval = 300

    /// Код задан.
    private(set) var isEnabled: Bool
    /// Разблокировка Face ID / Touch ID.
    private(set) var isBiometricEnabled: Bool
    /// Автоблокировка.
    private(set) var timeout: AppLockTimeout
    /// Приложение заблокировано.
    private(set) var isLocked: Bool

    /// Несекретные настройки и счётчики.
    @ObservationIgnored private let defaults: UserDefaults
    /// Соль и хеш кода.
    @ObservationIgnored private let secureStore: any SecureStoring
    /// Время на стене.
    @ObservationIgnored private let now: () -> Date
    /// Монотонное время с учётом сна, с.
    @ObservationIgnored private let uptime: () -> TimeInterval
    /// Когда приложение ушло в фон (монотонные с); `nil` — на виду.
    @ObservationIgnored private var backgroundAt: TimeInterval?

    /// Ключи хранения.
    private enum Keys {
        static let enabled = "lock.enabled"
        static let biometric = "lock.biometric"
        static let timeout = "lock.timeout"
        static let failures = "lock.failures"
        static let pausedUntil = "lock.pausedUntil"
        static let iterations = "lock.iterations"
        static let salt = "lock.salt"
        static let hash = "lock.hash"
    }

    /// Читает запись; код задан и флаг стоит — приложение сразу заблокировано (холодный старт).
    init(defaults: UserDefaults = .standard, secureStore: any SecureStoring = KeychainStore(),
         now: @escaping () -> Date = Date.init,
         uptime: @escaping () -> TimeInterval = { TimeInterval(clock_gettime_nsec_np(CLOCK_MONOTONIC)) / 1e9 }) {
        self.defaults = defaults
        self.secureStore = secureStore
        self.now = now
        self.uptime = uptime
        // Код есть в Keychain и флаг не стёрт переустановкой.
        let enabled = defaults.bool(forKey: Keys.enabled) && !(secureStore.string(for: Keys.hash) ?? "").isEmpty
        isEnabled = enabled
        isBiometricEnabled = enabled && defaults.bool(forKey: Keys.biometric)
        timeout = AppLockTimeout(rawValue: defaults.string(forKey: Keys.timeout) ?? "") ?? .minute
        isLocked = enabled
    }

    /// Задаёт новый код (4 цифры) и включает блокировку; приложение не блокирует.
    func setPin(_ pin: String) async {
        precondition(pin.count == Self.pinLength && pin.allSatisfy(\.isNumber))
        // Новая соль на каждый код.
        let salt = PinHasher.newSalt()
        // Хеш считается вне главного потока.
        let hash = await Task.detached { PinHasher.hash(pin, salt: salt, rounds: PinHasher.iterations) }.value
        secureStore.set(salt.base64EncodedString(), for: Keys.salt)
        secureStore.set(hash.base64EncodedString(), for: Keys.hash)
        defaults.set(PinHasher.iterations, forKey: Keys.iterations)
        defaults.set(true, forKey: Keys.enabled)
        resetFailures()
        isEnabled = true
        AppLog.shared.note(.talk, "блокировка: код задан")
    }

    /// Выключает блокировку и стирает код.
    func disable() {
        secureStore.set("", for: Keys.salt)
        secureStore.set("", for: Keys.hash)
        defaults.set(false, forKey: Keys.enabled)
        defaults.set(false, forKey: Keys.biometric)
        resetFailures()
        isEnabled = false
        isBiometricEnabled = false
        isLocked = false
        AppLog.shared.note(.talk, "блокировка: выключена")
    }

    /// Включает или выключает Face ID / Touch ID (только при заданном коде).
    func setBiometric(_ enabled: Bool) {
        guard isEnabled else { return }
        defaults.set(enabled, forKey: Keys.biometric)
        isBiometricEnabled = enabled
    }

    /// Меняет время автоблокировки.
    func setTimeout(_ value: AppLockTimeout) {
        defaults.set(value.rawValue, forKey: Keys.timeout)
        timeout = value
    }

    /// До какого времени ввод на паузе; `nil` — не на паузе.
    var pausedUntil: Date? {
        // Конец паузы на диске.
        let until = Date(timeIntervalSince1970: defaults.double(forKey: Keys.pausedUntil))
        return until > now() ? until : nil
    }

    /// Проверяет код; верный — снимает блокировку и сбрасывает счётчик.
    func check(_ pin: String) async -> PinCheck {
        if let pausedUntil { return .paused(until: pausedUntil) }
        guard isEnabled else { return .ok }
        // Соль и хеш.
        let salt = Data(base64Encoded: secureStore.string(for: Keys.salt) ?? "") ?? Data()
        let expected = Data(base64Encoded: secureStore.string(for: Keys.hash) ?? "") ?? Data()
        // Итераций у этого хеша.
        let rounds = defaults.object(forKey: Keys.iterations) as? Int ?? PinHasher.iterations
        // Совпал ли код.
        let ok = await Task.detached { PinHasher.matches(pin, salt: salt, rounds: rounds, expected: expected) }.value
        if ok {
            resetFailures()
            isLocked = false
            return .ok
        }
        // Неверных подряд с этой попыткой.
        let failures = defaults.integer(forKey: Keys.failures) + 1
        defaults.set(failures, forKey: Keys.failures)
        if failures < Self.maxAttempts { return .wrong(attemptsLeft: Self.maxAttempts - failures) }
        // Пауза: 30 с на пятой, дальше вдвое на каждой, не больше 5 минут.
        let pause = min(Self.firstPause * pow(2, Double(min(failures - Self.maxAttempts, 8))), Self.maxPause)
        // Конец паузы.
        let until = now().addingTimeInterval(pause)
        defaults.set(until.timeIntervalSince1970, forKey: Keys.pausedUntil)
        AppLog.shared.note(.talk, "блокировка: \(failures) неверных, пауза \(Int(pause)) с")
        return .paused(until: until)
    }

    /// Face ID / Touch ID подтверждены: снимает блокировку.
    func unlockWithBiometric() {
        resetFailures()
        isLocked = false
    }

    /// Приложение ушло в фон: запоминает время.
    func movedToBackground() {
        if !isLocked, backgroundAt == nil { backgroundAt = uptime() }
    }

    /// Приложение снова на виду: блокирует, если прошло время автоблокировки.
    func movedToForeground() {
        guard let since = backgroundAt else { return }
        backgroundAt = nil
        if isEnabled, uptime() - since >= timeout.seconds { isLocked = true }
    }

    /// Сбрасывает счётчик неверных и паузу.
    private func resetFailures() {
        defaults.set(0, forKey: Keys.failures)
        defaults.set(0.0, forKey: Keys.pausedUntil)
    }
}
