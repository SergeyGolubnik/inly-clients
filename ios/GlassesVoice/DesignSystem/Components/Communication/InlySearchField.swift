//
//  InlySearchField.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: поле поиска — лупа, текст, крестик очистки; капсула на заливке карточки.
//  Зачем: поиск по меткам контактов в списке «Общения» (как в мессенджерах, владелец 12.10) без системной панели
//  навигации на корне вкладки.
//  Связи: CommunicationScreen; `InlySymbol.search`, `InlyColor.surfaceCard`.
//

import SwiftUI

/// Поле поиска.
struct InlySearchField: View {
    /// Текст поиска.
    @Binding var text: String
    /// Подсказка в пустом поле.
    let prompt: String
    /// Подпись крестика для VoiceOver.
    let clearLabel: String
    /// Сразу поставить курсор в поле (поиск по чату открыт из меню; Ф9c).
    var focusOnAppear = false
    /// Курсор в поле.
    @FocusState private var focused: Bool

    /// Лупа, поле и крестик.
    var body: some View {
        HStack(spacing: InlySpacing.s) {
            Image(sova: InlySymbol.search)
                .foregroundStyle(InlyColor.textSecondary)
                .accessibilityHidden(true)
            // Подсказка — цветом вторичного текста: системная бледнее 4.5:1 (C-0126).
            TextField(prompt, text: $text, prompt: Text(prompt).foregroundStyle(InlyColor.textSecondary))
                .inlyFont(.body)
                .autocorrectionDisabled(true)
                .submitLabel(.search)
                .focused($focused)
            if !text.isEmpty {
                InlyIconButton(symbol: InlySymbol.removeItem, accessibilityLabel: clearLabel, style: .muted) { text = "" }
            }
        }
        .padding(.horizontal, InlySpacing.m)
        .padding(.vertical, InlySpacing.s)
        .background(InlyColor.surfaceCard, in: Capsule())
        .inlyContrastStroke(Capsule())
        .onAppear { if focusOnAppear { focused = true } }
    }
}

#if DEBUG
#Preview("Поиск") {
    // Текст поиска превью.
    @Previewable @State var text = String("Ann")
    InlySearchField(text: $text, prompt: String("Search contacts"), clearLabel: String("Clear"))
        .inlyPreviewCanvas()
}
#endif
