//
//  PushConsentHeader.swift
//  Inly · Уведомления: лист согласия · Подвью
//
//  Что делает: знак Inly и заголовок листа согласия на уведомления.
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018); знак приложения над заголовком, как в остальных листах.
//  Связи: PushConsentScreen, InlyMark, кит Sova*.
//

import SwiftUI

/// Знак Inly и заголовок листа уведомлений.
struct PushConsentHeader: View {
    /// Заголовок листа.
    let title: String

    /// Знак над заголовком, по левому краю.
    var body: some View {
        VStack(alignment: .leading, spacing: InlySpacing.xl) {
            InlyMark(size: InlySize.markHeader)
            Text(title)
                .inlyFont(.sheetTitle)
        }
    }
}

#if DEBUG
#Preview("Шапка листа уведомлений") {
    PushConsentHeader(title: L10n.Push.consentTitle)
        .inlyPreviewCanvas()
}
#endif
