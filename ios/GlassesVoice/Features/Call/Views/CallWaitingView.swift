//
//  CallWaitingView.swift
//  Inly · Звонок · Подвью
//
//  Что делает: «Ждём собеседника…» — подсказка, QR той же ссылки (показать через стол), «Отправить ссылку ещё раз» и
//  «Отменить».
//  Зачем: третье касание из трёх (план §5 сценарий 2): как только собеседник откроет ссылку, звонок начнётся сам.
//  Связи: InlyQRCode, InlyHintText, CallScreen.
//

import SwiftUI

/// Ожидание собеседника по ссылке.
struct CallWaitingView: View {
    /// Ссылка-звонок; `nil` — ещё создаётся.
    let link: URL?
    /// «Отправить ссылку ещё раз».
    let onShareAgain: () -> Void
    /// «Отменить».
    let onCancel: () -> Void

    /// Подсказка, QR, кнопки.
    var body: some View {
        VStack(spacing: InlySpacing.xxl) {
            InlyHintText(text: L10n.Call.waitingSubtitle, alignment: .center)
            if let link {
                InlyQRCode(text: link.absoluteString, accessibilityLabel: L10n.Call.waitingQrLabel)
            } else {
                ProgressView()
            }
            Spacer(minLength: InlySpacing.s)
            Button(action: onShareAgain) { Label(L10n.Call.waitingShareAgain, sova: InlySymbol.share) }
                .buttonStyle(.inlyPrimary(.wide))
                .disabled(link == nil)
            Button(L10n.Common.actionCancel, action: onCancel)
                .buttonStyle(.inlyQuiet)
                .accessibilityIdentifier(AccessibilityID.callHangUp)
        }
    }
}

#if DEBUG
#Preview("Ждём собеседника") {
    CallWaitingView(link: URL(string: "https://inly.chat/c/7K2M9QXA"), onShareAgain: {}, onCancel: {})
        .inlyPreviewCanvas()
}
#endif
