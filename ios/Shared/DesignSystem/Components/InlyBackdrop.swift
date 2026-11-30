//
//  InlyBackdrop.swift
//  Едва заметная фирменная подложка простых экранов (списки, чаты, настройки), 20.11:
//  фон экрана + два мягких пятна акцента по углам, чтобы экран не выглядел пустым и не мешал чтению.
//  Связи: `InlyColor.screenBackground`, `InlyColor.accent`; `InlyScreenScaffold`, `ContactChatScreen`, формы настроек.
//

import SwiftUI

/// Фон экрана с мягким градиентом акцента.
struct InlyBackdrop: View {
    /// Тема: в тёмной пятна чуть ярче, чтобы их было видно.
    @Environment(\.colorScheme) private var colorScheme

    /// Фон и два радиальных пятна (верх-лево, низ-право).
    var body: some View {
        // Прозрачность пятен акцента.
        let strength = colorScheme == .dark ? 0.12 : 0.07
        GeometryReader { geo in
            // Радиус пятна — от длинной стороны экрана.
            let radius = max(geo.size.width, geo.size.height) * 0.6
            ZStack {
                InlyColor.screenBackground
                RadialGradient(colors: [InlyColor.accent.opacity(strength), .clear],
                               center: .topLeading, startRadius: 0, endRadius: radius)
                RadialGradient(colors: [InlyColor.accent.opacity(strength * 0.7), .clear],
                               center: .bottomTrailing, startRadius: 0, endRadius: radius)
            }
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

extension View {
    /// Фирменная подложка под экран (вместо плоского `screenBackground`).
    func inlyBackdrop() -> some View {
        background { InlyBackdrop() }
    }

    /// Подложка под `Form`/`List`: системный фон списка скрыт.
    func inlyFormBackdrop() -> some View {
        scrollContentBackground(.hidden).inlyBackdrop()
    }
}
