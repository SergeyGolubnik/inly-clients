//
//  CallEndedView.swift
//  Inly · Звонок · Подвью
//
//  Что делает: «Звонок завершён» — причина (не отвечает, занято, не дозвониться, обрыв, предел…) или текст отказа,
//  длительность; действия: «Перезвонить» / «Перезвонить по той же ссылке», «Позвонить без перевода» (отказ по
//  балансу), «Открыть Настройки» (микрофон), «Что-то не так?» (жалоба), «Заблокировать на 24 часа» (гость), «Закрыть».
//  Зачем: план «Общение» §5 сценарии 7 и 8 — после звонка всегда понятно, что произошло и что сделать дальше.
//  Связи: CallViewModel, InlyHintText, CallScreen, AccessibilityID.callClose.
//

import SwiftUI

/// Конец звонка.
struct CallEndedView: View {
    /// Модель экрана звонка (значения и намерения).
    let viewModel: CallViewModel

    /// Причина, длительность и действия.
    var body: some View {
        VStack(spacing: InlySpacing.m) {
            if let reason = viewModel.endedReasonText {
                Text(reason)
                    .inlyFont(.callout)
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: .infinity)
            }
            if let duration = viewModel.endedDurationText { InlyHintText(text: duration, alignment: .center) }
            Spacer(minLength: InlySpacing.l)
            if viewModel.needsMicrophoneSettings {
                Button(L10n.Call.micOpenSettings, action: viewModel.openSettings).buttonStyle(.inlyPrimary(.wide))
            }
            if let recall = viewModel.recallTitle {
                Button(action: { Task { await viewModel.recall() } }) { Label(recall, sova: InlySymbol.call) }
                    .buttonStyle(.inlyPrimary(.wide))
            }
            if viewModel.canBlockGuest {
                Button(action: { Task { await viewModel.blockGuest() } }) { Label(L10n.Call.endedBlockGuest, sova: InlySymbol.block) }
                    .buttonStyle(.inlyQuiet)
            }
            Button(L10n.Common.actionClose, action: viewModel.close)
                .buttonStyle(.inlyQuiet)
                .accessibilityIdentifier(AccessibilityID.callClose)
        }
        // Кнопки — выше от нижнего края (владелец 19.10).
        .padding(.bottom, InlySpacing.callEndedActionsLift)
    }
}

#if DEBUG
#Preview("Звонок завершён") {
    // Контейнер превью.
    let container = AppContainer.preview()
    CallEndedView(viewModel: CallViewModel(container: container))
        .inlyPreviewCanvas()
}
#endif
