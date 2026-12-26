//
//  InlyBackdrop.swift
//  Едва заметная фирменная подложка простых экранов (списки, чаты, настройки), 20.11:
//  фон экрана + два мягких пятна акцента по углам + узор «Контур» (C-0124), чтобы экран не выглядел пустым и не мешал чтению.
//  Плитка узора — InlyPattern.imageset, её собирает design/pattern/build.py. Аналог на Android — InlyBackdrop.kt.
//  Связи: `InlyColor.screenBackground`, `InlyColor.accent`; `InlyScreenScaffold`, `ContactChatScreen`, формы настроек.
//

import SwiftUI

/// Насколько виден узор: в чате ярче, на экранах со списками и формами тише, чтобы не спорить с текстом.
enum InlyPattern: Double {
    case screen = 0.07
    case chat = 0.13
}

/// Фон экрана с мягким градиентом акцента и узором.
struct InlyBackdrop: View {
    /// Насколько виден узор.
    var pattern = InlyPattern.screen
    /// «Увеличить контраст»: узор убираем, остаётся ровный фон.
    @Environment(\.colorSchemeContrast) private var contrast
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
                if contrast == .standard {
                    RadialGradient(colors: [InlyColor.accent.opacity(strength), .clear],
                                   center: .topLeading, startRadius: 0, endRadius: radius)
                    RadialGradient(colors: [InlyColor.accent.opacity(strength * 0.7), .clear],
                                   center: .bottomTrailing, startRadius: 0, endRadius: radius)
                    Image(.inlyPattern)
                        .resizable(resizingMode: .tile)
                        .foregroundStyle(InlyColor.accent)
                        .opacity(pattern.rawValue)
                }
            }
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// Граница формы при «Высоком контрасте»: в нём фон и карточка одного цвета (C-0126, ADR-116).
private struct ContrastStroke<S: Shape>: ViewModifier {
    /// Форма.
    let shape: S
    /// Контраст системы или режима чтения.
    @Environment(\.colorSchemeContrast) private var contrast

    /// Содержимое с границей или без неё.
    func body(content: Content) -> some View {
        content.overlay { if contrast == .increased { shape.stroke(InlyColor.surfaceCardStroke) } }
    }
}

extension View {
    /// Граница формы, видна только при высоком контрасте.
    func inlyContrastStroke(_ shape: some Shape) -> some View {
        modifier(ContrastStroke(shape: shape))
    }

    /// Фирменная подложка под экран (вместо плоского `screenBackground`).
    func inlyBackdrop(_ pattern: InlyPattern = .screen) -> some View {
        background { InlyBackdrop(pattern: pattern) }
    }

    /// Подложка под `Form`/`List`: системный фон списка скрыт.
    func inlyFormBackdrop() -> some View {
        scrollContentBackground(.hidden).inlyBackdrop()
    }
}
