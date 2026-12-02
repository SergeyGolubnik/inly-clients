//
//  InlyPinPad.swift
//  Inly · Дизайн-система: код-пароль
//
//  Что делает: точки введённых цифр кода и цифровая клавиатура 3×4 (цифры, «стереть»).
//  Зачем: экран блокировки и ввод кода в Настройках выглядят одинаково (C-0047); размеры и цвета — только в ките.
//  Связи: InlySize.pinKey/pinDot, InlyColor; используют PinEntryView. Аналог на Android — InlyPinPad.kt.
//

import SwiftUI

/// Точки кода.
struct InlyPinDots: View {
    /// Закрашено точек.
    let filled: Int
    /// Всего точек.
    let length: Int
    /// Неверный код — красные.
    var isError = false

    /// Ряд точек.
    var body: some View {
        HStack(spacing: InlySpacing.l) {
            ForEach(0..<length, id: \.self) { index in
                Circle()
                    .fill(index < filled ? (isError ? InlyColor.error : InlyColor.accent) : Color.clear)
                    .overlay(Circle().stroke(InlyColor.textSecondary, lineWidth: index < filled ? 0 : 1))
                    .frame(width: InlySize.pinDot, height: InlySize.pinDot)
            }
        }
        .accessibilityHidden(true)
    }
}

/// Цифровая клавиатура кода.
struct InlyPinPad: View {
    /// Нажата цифра.
    let onDigit: (Character) -> Void
    /// «Стереть».
    let onDelete: () -> Void
    /// Подпись «стереть» для VoiceOver.
    let deleteLabel: String
    /// Нажатия принимаются (нет паузы).
    var isEnabled = true

    /// Раскладка по строкам; пробел — пустое место, `<` — «стереть».
    private let rows: [[Character]] = ["123", "456", "789", " 0<"].map(Array.init)

    /// Клавиатура.
    var body: some View {
        VStack(spacing: InlySpacing.l) {
            ForEach(rows.indices, id: \.self) { row in
                HStack(spacing: InlySpacing.screen) {
                    ForEach(rows[row], id: \.self) { key in
                        cell(key)
                    }
                }
            }
        }
        .disabled(!isEnabled)
    }

    /// Кнопка или пустое место.
    @ViewBuilder
    private func cell(_ key: Character) -> some View {
        switch key {
        case " ":
            Color.clear.frame(width: InlySize.pinKey, height: InlySize.pinKey)
        case "<":
            Button(action: onDelete) {
                Image(systemName: InlySymbol.backspace).inlyFont(.headline).frame(width: InlySize.pinKey, height: InlySize.pinKey)
            }
            .buttonStyle(PinKeyStyle())
            .accessibilityLabel(deleteLabel)
            .accessibilityIdentifier("pin_delete")
        default:
            Button { onDigit(key) } label: {
                Text(String(key)).inlyFont(.pageTitle).frame(width: InlySize.pinKey, height: InlySize.pinKey)
            }
            .buttonStyle(PinKeyStyle())
            .accessibilityIdentifier("pin_key_\(key)")
        }
    }
}

/// Круглая кнопка клавиатуры: подсветка при нажатии.
private struct PinKeyStyle: ButtonStyle {
    /// Круг с содержимым.
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .foregroundStyle(InlyColor.textPrimary)
            .background(Circle().fill(InlyColor.pinKey).opacity(configuration.isPressed ? 0.5 : 1))
    }
}

#if DEBUG
#Preview("Код") {
    VStack(spacing: InlySpacing.xl) {
        InlyPinDots(filled: 2, length: 4)
        InlyPinPad(onDigit: { _ in }, onDelete: {}, deleteLabel: "Delete")
    }
}
#endif
