//
//  InlyOverlineHeader.swift
//  Inly · Кит «Sova» · Компоненты · Текст
//
//  Что делает: надзаголовок секции — caption bold, вторичный цвет, ПРОПИСНЫЕ через `textCase`; справа — любое
//  дополнение (время, тихая кнопка «Очистить»).
//  Зачем: одинаковые шапки карточек «Снимок», «Диалог», «Заметки».
//  Связи: `InlyQuietButtonStyle`, `InlyHintText`; «Разговор» (фаза 4).
//

import SwiftUI

/// Надзаголовок с дополнением справа; `title` уже локализован вызывающим.
struct InlyOverlineHeader<Trailing: View>: View {
    /// Текст надзаголовка.
    let title: String
    /// Дополнение справа.
    let trailing: Trailing

    /// Надзаголовок с дополнением справа.
    init(_ title: String, @ViewBuilder trailing: () -> Trailing) {
        self.title = title
        self.trailing = trailing()
    }

    /// Строка: текст, распорка, дополнение.
    var body: some View {
        HStack {
            Text(title)
                .inlyFont(.captionBold)
                .foregroundStyle(InlyColor.secondaryStyle)
                .textCase(.uppercase)
            Spacer()
            trailing
        }
    }
}

/// Удобные варианты надзаголовка секции.
extension InlyOverlineHeader where Trailing == EmptyView {
    /// Надзаголовок без дополнения.
    init(_ title: String) {
        self.init(title) { EmptyView() }
    }
}

#if DEBUG
#Preview("Надзаголовок") {
    VStack(spacing: InlySpacing.m) {
        InlyOverlineHeader(String("Dialogue")) {
            Button(String("Clear")) {}.buttonStyle(.inlyQuiet).inlyFont(.caption)
        }
        InlyOverlineHeader(String("Snapshot")) {
            InlyHintText(text: String("14:02"), kind: .meta)
        }
        InlyOverlineHeader(String("Notes"))
    }
    .inlyPreviewCanvas()
}
#endif
