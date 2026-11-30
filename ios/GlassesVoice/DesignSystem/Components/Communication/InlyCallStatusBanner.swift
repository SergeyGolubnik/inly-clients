//
//  InlyCallStatusBanner.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: строка статуса звонка — символ, текст и (необязательно) кнопка справа на заливке тона; статус всегда
//  текстом, не только цветом (доступность).
//  Зачем: «Звонок на удержании», «Связь восстанавливается…», «Звонок скоро завершится» (план §5 сценарии 2, 6, 7).
//  Связи: CallActiveView; `InlyTone`, `InlyOpacity.bannerFill`, `InlyRadius.banner`.
//

import SwiftUI

/// Баннер статуса звонка.
struct InlyCallStatusBanner: View {
    /// Символ слева.
    let symbol: String
    /// Текст статуса.
    let message: String
    /// Тон.
    var tone: InlyTone = .accent
    /// Подпись действия справа; `nil` — без действия.
    var actionTitle: String?
    /// Действие.
    var action: () -> Void = {}

    /// Строка статуса; с действием — кнопка.
    var body: some View {
        if let actionTitle {
            Button(action: action) { content(actionTitle: actionTitle) }.buttonStyle(.plain)
        } else {
            content(actionTitle: nil)
        }
    }

    /// Содержимое баннера.
    private func content(actionTitle: String?) -> some View {
        HStack(spacing: InlySpacing.s) {
            Image(sova: symbol).accessibilityHidden(true)
            Text(message).frame(maxWidth: .infinity, alignment: .leading)
            if let actionTitle { Text(actionTitle).fontWeight(.semibold) }
        }
        .inlyFont(.footnote)
        .foregroundStyle(tone.color)
        .padding(InlySpacing.bannerPadding)
        .background(tone.color.opacity(InlyOpacity.bannerFill), in: RoundedRectangle(cornerRadius: InlyRadius.banner))
        .accessibilityElement(children: .combine)
    }
}

#if DEBUG
#Preview("Статус звонка") {
    VStack(spacing: InlySpacing.m) {
        InlyCallStatusBanner(symbol: InlySymbol.call, message: String("On the call"), tone: .other)
        InlyCallStatusBanner(symbol: InlySymbol.reconnecting, message: String("Reconnecting…"), tone: .warning)
        InlyCallStatusBanner(symbol: InlySymbol.callOnHold, message: String("On hold"), tone: .warning,
                             actionTitle: String("Return to the call"))
    }
    .inlyPreviewCanvas()
}
#endif
