//
//  InlyHeroTitle.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Содержимое
//
//  Что делает: крупный заголовок с подзаголовком: экранный (42 rounded bold, слева, подзаголовок вторичным) или
//  страничный (28 rounded bold по центру с ужатием до 0.8, подзаголовок `.body` по центру); под ними — любое дополнение
//  (строка статуса настройки). Кегли растут с Dynamic Type.
//  Зачем: заголовок «Разговор» и заголовки страниц онбординга.
//  Связи: `.inlyFont(.heroDisplay/.pageTitle)`; «Разговор», онбординг (фаза 4).
//

import SwiftUI

/// Крупный заголовок; тексты уже локализованы.
struct InlyHeroTitle<Accessory: View>: View {
    /// Вид заголовка.
    enum Style {
        /// Заголовок экрана: слева, 42 pt, промежуток 10.
        case screen
        /// Заголовок страницы онбординга: по центру, 28 pt, промежуток 22.
        case page
    }

    /// Заголовок.
    let title: String
    /// Подзаголовок (необязательный).
    let subtitle: String?
    /// Вид.
    let style: Style
    /// Дополнение под подзаголовком.
    let accessory: Accessory

    /// Заголовок с дополнением.
    init(_ title: String, subtitle: String? = nil, style: Style = .screen, @ViewBuilder accessory: () -> Accessory) {
        self.title = title
        self.subtitle = subtitle
        self.style = style
        self.accessory = accessory()
    }

    /// Столбец по виду.
    var body: some View {
        switch style {
        case .screen:
            VStack(alignment: .leading, spacing: InlySpacing.sm) {
                Text(title).inlyFont(.heroDisplay)
                if let subtitle {
                    Text(subtitle).foregroundStyle(InlyColor.secondaryStyle)
                }
                accessory
            }
        case .page:
            VStack(spacing: InlySpacing.xxxl) {
                Text(title)
                    .inlyFont(.pageTitle)
                    .minimumScaleFactor(0.8)
                    .multilineTextAlignment(.center)
                if let subtitle {
                    Text(subtitle)
                        .inlyFont(.body)
                        .foregroundStyle(InlyColor.secondaryStyle)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, InlySpacing.s)
                }
                accessory
            }
        }
    }
}

/// Удобные варианты крупного заголовка.
extension InlyHeroTitle where Accessory == EmptyView {
    /// Заголовок без дополнения.
    init(_ title: String, subtitle: String? = nil, style: Style = .screen) {
        self.init(title, subtitle: subtitle, style: style) { EmptyView() }
    }
}

#if DEBUG
#Preview("Крупный заголовок") {
    VStack(alignment: .leading, spacing: InlySpacing.screen) {
        InlyHeroTitle(String("Conversation"), subtitle: String("Talk through any headset.")) {
            InlyStatusText(text: String("Server · ready"), kind: .ok)
        }
        InlyHeroTitle(String("Meet Inly"), subtitle: String("A messenger for your own people."), style: .page)
            .frame(maxWidth: .infinity)
    }
    .inlyPreviewCanvas()
}
#endif
