//
//  SosHoldButton.swift
//  Inly · SOS
//
//  Что делает: круглая красная кнопка, которая срабатывает только после двух секунд удержания, и вход в SOS из чатов.
//  Зачем: SOS не должен уйти от касания в кармане (C-0117, ADR-108).
//  Связи: SosScreen, CommunicationScreen; на Android — InlyHoldButton.kt.
//

import SwiftUI

/// Кнопка удержания.
struct SosHoldButton: View {
    /// Удержали до конца.
    let onHeld: () -> Void
    /// Двойное касание VoiceOver: удерживать с ним неудобно, отсчёт длиннее.
    let onAccessible: () -> Void
    /// Палец на кнопке.
    @State private var isPressed = false
    /// Сработала: отклик.
    @State private var fired = 0

    /// Сколько держать, секунды.
    private static let hold = 2.0

    /// Круг, надпись и кольцо удержания.
    var body: some View {
        Text(L10n.Sos.title)
            .inlyFont(.screenTitle)
            .foregroundStyle(.white)
            .frame(width: InlySize.illustrationMin, height: InlySize.illustrationMin)
            .background(InlyColor.error, in: Circle())
            .overlay {
                Circle()
                    .trim(from: 0, to: isPressed ? 1 : 0)
                    .stroke(.white, style: StrokeStyle(lineWidth: InlySpacing.s, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .padding(InlySpacing.s)
                    .animation(isPressed ? .linear(duration: Self.hold) : nil, value: isPressed)
            }
            .contentShape(Circle())
            .onLongPressGesture(minimumDuration: Self.hold, maximumDistance: InlySize.illustrationMin / 2) {
                fired += 1
                onHeld()
            } onPressingChanged: { isPressed = $0 }
            .sensoryFeedback(.warning, trigger: fired)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(L10n.Sos.send)
            .accessibilityAddTraits(.isButton)
            .accessibilityAction { onAccessible() }
            .accessibilityIdentifier(AccessibilityID.sosHold)
    }
}

/// Вход в SOS над списком чатов; никто не выбран или кнопку убрали в Настройках — её нет.
struct SosEntryButton: View {
    /// SOS этого телефона.
    let sos: SosService
    /// Открыть экран.
    let onOpen: () -> Void

    /// Сама кнопка ничего не отправляет.
    var body: some View {
        if sos.isReady {
            ChatLargeButton(title: sos.isActive ? L10n.Sos.running : L10n.Sos.title, symbol: InlySymbol.errorTriangle,
                            primary: sos.isActive, action: onOpen)
                .accessibilityLabel(sos.isActive ? L10n.Sos.running : L10n.Sos.open)
                .accessibilityIdentifier(AccessibilityID.sosOpen)
        }
    }
}

#if DEBUG
#Preview("Удержание") {
    SosHoldButton {} onAccessible: {}
}
#endif
