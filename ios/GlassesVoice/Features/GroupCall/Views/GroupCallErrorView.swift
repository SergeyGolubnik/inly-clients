//
//  GroupCallErrorView.swift
//  Inly · Групповой звонок · Подвью
//
//  Что делает: отказ входа в групповой звонок — текст («В звонке уже 6 человек», «Не удалось подключиться к звонку»)
//  и кнопка «Закрыть» вместо сетки.
//  Зачем: сервер может не пустить (409 предел, 503 выключено, сеть) — человек должен видеть причину и закрыть окно,
//  а не пустую сетку с «Выйти».
//  Связи: GroupCallViewModel (`errorText`, `close`), GroupCallScreen.
//

import SwiftUI

/// Отказ входа в групповой звонок.
struct GroupCallErrorView: View {
    /// Текст отказа.
    let message: String
    /// «Закрыть»: окно звонка закрывается.
    let onClose: () -> Void

    /// Текст по центру и кнопка «Закрыть».
    var body: some View {
        VStack(spacing: InlySpacing.l) {
            Spacer(minLength: InlySpacing.l)
            Text(message)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.textPrimary)
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity)
            Button(L10n.Common.actionClose, action: onClose)
                .buttonStyle(.inlyPrimary(.wide))
            Spacer(minLength: InlySpacing.l)
        }
    }
}

#if DEBUG
#Preview("Групповой звонок: отказ") {
    GroupCallErrorView(message: String("В звонке уже 6 человек"), onClose: {})
        .inlyPreviewCanvas()
        .preferredColorScheme(.dark)
}
#endif
