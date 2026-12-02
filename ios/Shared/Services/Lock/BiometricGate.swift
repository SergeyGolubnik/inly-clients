//
//  BiometricGate.swift
//  Inly · Блокировка
//
//  Что делает: говорит, есть ли Face ID / Touch ID, и спрашивает их у системы.
//  Зачем: C-0047, ADR-066 — биометрия лишь быстрый путь к заданному коду; отказ и ошибка оставляют ввод кода.
//  Связи: AppLockScreen, SettingsLockSection; Info.plist — NSFaceIDUsageDescription.
//

import LocalAuthentication

/// Face ID / Touch ID телефона.
enum BiometricGate {
    /// Есть ли настроенные Face ID или Touch ID.
    static var isAvailable: Bool {
        LAContext().canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: nil)
    }

    /// Face ID (а не Touch ID).
    static var isFaceID: Bool {
        // Контекст проверки.
        let context = LAContext()
        _ = context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: nil)
        return context.biometryType == .faceID
    }

    /// Спрашивает систему; `true` — подтверждено.
    static func authenticate(reason: String) async -> Bool {
        // Контекст: без запасного «Ввести код телефона» — запасной путь здесь свой код Inly.
        let context = LAContext()
        context.localizedFallbackTitle = ""
        return (try? await context.evaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, localizedReason: reason))
            ?? false
    }
}
