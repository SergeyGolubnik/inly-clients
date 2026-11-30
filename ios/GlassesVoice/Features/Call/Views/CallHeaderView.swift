//
//  CallHeaderView.swift
//  Inly · Звонок · Подвью
//
//  Что делает: шапка звонка — крупный аватар (инициалы или сова), имя собеседника и строка статуса или таймер
//  (таймер — слева направо и в RTL; VoiceOver объявляет его раз в минуту через обычное чтение).
//  Зачем: одна шапка у ожидания, разговора и конца звонка (план §5 сценарий 5).
//  Связи: InlyAvatar, CallScreen.
//

import SwiftUI
import UIKit

/// Шапка звонка.
struct CallHeaderView: View {
    /// Имя собеседника.
    let name: String
    /// Инициалы (пусто — сова).
    let initials: String
    /// Фото собеседника; nil — инициалы.
    var image: UIImage?
    /// Статус или таймер; `nil` — без строки.
    let status: String?
    /// Без аватара (поверх видео собеседника — его и так видно).
    var compact = false

    /// Аватар, имя, статус.
    var body: some View {
        VStack(spacing: InlySpacing.m) {
            if !compact {
                InlyAvatar(initials: initials, tone: .accent, size: InlySize.avatarLarge, image: image)
            }
            Text(name)
                .inlyFont(.screenTitle)
                .multilineTextAlignment(.center)
                .accessibilityAddTraits(.isHeader)
            if let status {
                Text(status)
                    .inlyFont(.callout)
                    .monospacedDigit()
                    .foregroundStyle(InlyColor.textSecondary)
                    .environment(\.layoutDirection, .leftToRight)
            }
        }
        .padding(.top, compact ? InlySpacing.m : InlySpacing.xxl)
    }
}

#if DEBUG
#Preview("Шапка звонка") {
    CallHeaderView(name: String("Anna Petrova"), initials: String("AP"), status: String("3:05"))
        .inlyPreviewCanvas()
}
#endif
