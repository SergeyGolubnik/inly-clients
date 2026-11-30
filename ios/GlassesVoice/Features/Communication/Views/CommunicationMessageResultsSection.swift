//
//  CommunicationMessageResultsSection.swift
//  Inly · Общение · Подвью
//
//  Что делает: карточка «Сообщения» под найденными чатами: имя, дата, фрагмент; касание открывает чат на сообщении.
//  Зачем: C-0045 — поиск по сообщениям во всех чатах.
//  Связи: MessageSearchResult, CommunicationViewModel (openMessage), CommunicationScreen.
//

import SwiftUI

/// Раздел «Сообщения» в поиске.
struct CommunicationMessageResultsSection: View {
    /// Найденные сообщения.
    let results: [MessageSearchResult]
    /// Касание результата.
    let onSelect: (MessageSearchResult) -> Void

    /// Заголовок и строки.
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(L10n.Communication.sectionMessages)
                .inlyFont(.bodyEmphasized)
                .foregroundStyle(InlyColor.textPrimary)
                .padding(.horizontal, InlySpacing.listRowHorizontal)
                .padding(.vertical, InlySpacing.m)
            ForEach(results) { result in
                Divider().padding(.leading, InlySpacing.listRowHorizontal)
                Button { onSelect(result) } label: { row(result) }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("search.message.\(result.id)")
            }
        }
        .inlyCard(.list)
    }

    /// Строка результата.
    private func row(_ result: MessageSearchResult) -> some View {
        VStack(alignment: .leading, spacing: InlySpacing.xs) {
            HStack(spacing: InlySpacing.s) {
                Text(result.title).inlyFont(.bodyEmphasized).foregroundStyle(InlyColor.textPrimary).lineLimit(1)
                Spacer(minLength: InlySpacing.s)
                Text(result.createdAt.formatted(date: .abbreviated, time: .shortened))
                    .inlyFont(.footnote).foregroundStyle(InlyColor.textSecondary)
            }
            Text(result.snippet).inlyFont(.footnote).foregroundStyle(InlyColor.textSecondary).lineLimit(2)
        }
        .padding(.horizontal, InlySpacing.listRowHorizontal)
        .padding(.vertical, InlySpacing.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(Rectangle())
    }
}

#if DEBUG
#Preview("Общение: найденные сообщения") {
    CommunicationMessageResultsSection(results: [
        MessageSearchResult(id: "m1", contactID: "c1", title: "Анна", snippet: "Купить хлеб и молоко", createdAt: .now),
        MessageSearchResult(id: "m2", contactID: "c2", title: "Борис", snippet: "…завтра хлеб привезут", createdAt: .now.addingTimeInterval(-86_400))
    ], onSelect: { _ in })
    .inlyPreviewCanvas()
}
#endif
