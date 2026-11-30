//
//  InlyErrorCard.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Содержимое
//
//  Что делает: карточка ошибки в двух раскладках: столбец «иконка + текст оранжевым» и ряд действий (как в «Разговоре»)
//  или строка «иконка, текст, крестик» (как в «Переводе»).
//  Зачем: ошибки на экранах выглядят одинаково; действия и их подписи задаёт вызывающий, идентификатор — снаружи.
//  Связи: `.inlyCard()`, `InlySymbol`, `InlyColor.warning`; «Разговор», «Перевод» (фаза 4).
//
//  ⚠ Сейчас экраны используют разные иконки (exclamationmark.circle и triangle.fill); свести к одной — решение фазы 4.
//

import SwiftUI

/// Карточка ошибки; `message` уже локализован.
struct InlyErrorCard<Actions: View>: View {
    /// Раскладка карточки.
    private enum Layout {
        /// Столбец: текст с иконкой, под ним ряд действий.
        case stacked
        /// Строка: иконка, текст, кнопка-крестик.
        case inline(dismissLabel: String, onDismiss: () -> Void)
    }

    /// Текст ошибки.
    let message: String
    /// Имя SF Symbol иконки.
    let symbol: String
    /// Раскладка.
    private let layout: Layout
    /// Ряд действий (для столбца).
    private let actions: Actions

    /// Столбец с рядом действий (кнопки — тихие или обычные, по выбору вызывающего).
    init(message: String, symbol: String = InlySymbol.errorCircle, @ViewBuilder actions: () -> Actions) {
        self.message = message
        self.symbol = symbol
        self.layout = .stacked
        self.actions = actions()
    }

    /// Карточка по раскладке.
    var body: some View {
        switch layout {
        case .stacked:
            VStack(alignment: .leading, spacing: InlySpacing.sm) {
                Label(message, sova: symbol)
                    .foregroundStyle(InlyColor.warning)
                HStack(spacing: InlySpacing.l) {
                    actions
                }
            }
            .inlyFont(.subheadline)
            .inlyCard()
        case let .inline(dismissLabel, onDismiss):
            HStack(alignment: .top, spacing: InlySpacing.m) {
                Image(sova: symbol).foregroundStyle(InlyColor.warning)
                Text(message).inlyFont(.subheadline)
                Spacer()
                InlyIconButton(symbol: InlySymbol.close, accessibilityLabel: dismissLabel, action: onDismiss)
            }
            .inlyCard()
        }
    }
}

/// Удобные варианты карточки ошибки.
extension InlyErrorCard where Actions == EmptyView {
    /// Строка с крестиком; `dismissLabel` — подпись VoiceOver крестика.
    init(message: String, symbol: String = InlySymbol.errorTriangle, dismissLabel: String, onDismiss: @escaping () -> Void) {
        self.message = message
        self.symbol = symbol
        self.layout = .inline(dismissLabel: dismissLabel, onDismiss: onDismiss)
        self.actions = EmptyView()
    }
}

#if DEBUG
#Preview("Карточка ошибки") {
    VStack(spacing: InlySpacing.xxl) {
        InlyErrorCard(message: String("Microphone access is off.")) {
            Button(String("Open Settings")) {}
            Button(String("Hide")) {}.buttonStyle(.inlyQuiet)
        }
        InlyErrorCard(message: String("The connection was lost."), dismissLabel: String("Dismiss")) {}
    }
    .inlyPreviewCanvas()
}
#endif
