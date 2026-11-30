//
//  CallIncomingView.swift
//  Inly · Звонок · Подвью
//
//  Что делает: входящий звонок в приложении (без CallKit: Китай, CallKit выключен сервером или сборкой) — две большие
//  кнопки «Отклонить» и «Ответить»; кто звонит и «с переводом» — в шапке экрана звонка.
//  Зачем: план «Общение», фаза 5 и §4.3 (запасной путь `features.callkit=false`): входящий обычным пушем, звонок на
//  переднем плане.
//  Связи: CallScreen (стадия `.incoming`), CallViewModel (ответ, отказ), InlyCallControlBar, InlyCallControlButton.
//

import SwiftUI

/// Входящий звонок без CallKit.
struct CallIncomingView: View {
    /// «Ответить».
    let onAnswer: () -> Void
    /// «Отклонить».
    let onDecline: () -> Void
    /// Входящий видеозвонок (камера включится после ответа).
    var isVideo = false

    /// Кнопки внизу экрана.
    var body: some View {
        VStack(spacing: InlySpacing.xxl) {
            Spacer()
            InlyHintText(text: isVideo ? L10n.Call.incomingVideoTitle : L10n.Call.incomingTitle, alignment: .center)
            InlyCallControlBar {
                InlyCallControlButton(symbol: InlySymbol.phoneDown, title: L10n.Call.incomingDecline, style: .end, action: onDecline)
                    .accessibilityIdentifier(AccessibilityID.callDecline)
                InlyCallControlButton(symbol: InlySymbol.call, title: L10n.Call.incomingAnswer, style: .on, action: onAnswer)
                    .accessibilityIdentifier(AccessibilityID.callAnswer)
            }
        }
    }
}

#if DEBUG
#Preview("Звонок: входящий") {
    CallIncomingView(onAnswer: {}, onDecline: {})
        .inlyPreviewCanvas()
}

#Preview("Звонок: входящий видеозвонок") {
    CallIncomingView(onAnswer: {}, onDecline: {}, isVideo: true)
        .inlyPreviewCanvas()
}
#endif
