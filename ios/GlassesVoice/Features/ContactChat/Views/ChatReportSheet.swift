//
//  ChatReportSheet.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: лист «Пожаловаться» на сообщение группы — причины «Спам», «Оскорбление» и «Другое»; закрытие листа
//  ничего не отправляет.
//  Зачем: жалоба уходит владельцу и админам группы копией содержимого (ADR-024, ADR-071 п.6) — причина выбирается
//  явно, а не угадывается.
//  Связи: ContactChatScreen (лист), ContactChatViewModel+Messages (`report`), GroupsService.report, InlySheetScaffold,
//  InlyActionRow; аналог на Android — ChatReportSheet.kt.
//

import SwiftUI

/// Лист «Пожаловаться»: причина уходит вызывающему (`spam`, `abuse`, `other`).
struct ChatReportSheet: View {
    /// Причина выбрана: код причины для сервера.
    let onChoose: (String) -> Void
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// Причина «спам».
    private static let spam = "spam"
    /// Причина «оскорбление».
    private static let abuse = "abuse"
    /// Причина «другое».
    private static let other = "other"

    /// Заголовок и три причины.
    var body: some View {
        InlySheetScaffold(title: L10n.Groups.reportTitle, closeTitle: L10n.Common.actionCancel, onClose: { dismiss() }) {
            VStack(spacing: InlySpacing.xxs) {
                InlyActionRow(L10n.Groups.reasonSpam, symbol: InlySymbol.block) { choose(Self.spam) }
                InlyActionRow(L10n.Groups.reasonAbuse, symbol: InlySymbol.errorTriangle) { choose(Self.abuse) }
                InlyActionRow(L10n.Groups.reasonOther, symbol: InlySymbol.question) { choose(Self.other) }
            }
            .inlyCard()
        }
        .presentationDetents([.medium])
    }

    /// Выбор причины: лист закрывается, жалоба уходит вызывающему.
    private func choose(_ reason: String) {
        onChoose(reason)
        dismiss()
    }
}

#if DEBUG
#Preview("Пожаловаться") {
    ChatReportSheet { _ in }
}
#endif
