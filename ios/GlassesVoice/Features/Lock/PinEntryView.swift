//
//  PinEntryView.swift
//  Inly · Блокировка
//
//  Что делает: экран ввода кода: замок, заголовок, точки, сообщение, клавиатура и кнопки снизу; сообщение под
//  точками (неверный код, пауза, коды не совпали).
//  Зачем: один вид для экрана блокировки и ввода кода в Настройках (C-0047).
//  Связи: InlyPinDots, InlyPinPad; родители — AppLockScreen, SettingsLockSection. Аналог на Android —
//  PinEntryContent.kt, PinMessage.kt.
//

import SwiftUI

/// Сообщение под точками кода.
enum PinMessage: Equatable {
    /// Код неверный, осталось попыток.
    case wrong(attemptsLeft: Int)
    /// Ввод на паузе ещё столько секунд.
    case paused(seconds: Int)
    /// Повтор не совпал.
    case mismatch

    /// Текст.
    var text: String {
        switch self {
        case let .wrong(left): L10n.Lock.errorWrong(left)
        case let .paused(seconds): L10n.Lock.errorPaused(seconds)
        case .mismatch: L10n.Lock.errorMismatch
        }
    }
}

/// Ввод кода на весь экран.
struct PinEntryView<Footer: View>: View {
    /// Заголовок.
    let title: String
    /// Введено цифр.
    let filled: Int
    /// Сообщение под точками.
    let message: PinMessage?
    /// Клавиатура принимает нажатия.
    var isEnabled = true
    /// Нажата цифра.
    let onDigit: (Character) -> Void
    /// «Стереть».
    let onDelete: () -> Void
    /// Кнопки под клавиатурой.
    @ViewBuilder let footer: () -> Footer

    /// Экран ввода.
    var body: some View {
        VStack(spacing: InlySpacing.l) {
            Spacer(minLength: 0)
            Image(systemName: InlySymbol.lock)
                .inlyFont(.heroDisplay)
                .foregroundStyle(InlyColor.accent)
            Text(title).inlyFont(.sheetTitle).multilineTextAlignment(.center)
            InlyPinDots(filled: filled, length: AppLock.pinLength, isError: message != nil)
            Text(message?.text ?? " ")
                .inlyFont(.footnote)
                .foregroundStyle(InlyColor.error)
                .multilineTextAlignment(.center)
            InlyPinPad(onDigit: onDigit, onDelete: onDelete, deleteLabel: L10n.Lock.actionDelete, isEnabled: isEnabled)
            footer()
            Spacer(minLength: 0)
        }
        .padding(InlySpacing.screen)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(InlyColor.screenBackground.ignoresSafeArea())
        .accessibilityElement(children: .contain)
    }
}

#if DEBUG
#Preview("Ввод кода") {
    PinEntryView(title: L10n.Lock.titleEnter, filled: 2, message: .wrong(attemptsLeft: 3),
                 onDigit: { _ in }, onDelete: {}) { EmptyView() }
}
#endif
