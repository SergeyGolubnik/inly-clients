//
//  ContactChatHeader.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: шапка экрана контакта в панели навигации — маленький аватар, имя (у включённого таймера исчезающих —
//  со значком ⏱) и подпись («Говорит на: …»); касание открывает «Инфо», как в мессенджерах.
//  Зачем: экран контакта «как в WhatsApp» (владелец 12.10).
//  Связи: InlyAvatar, ContactChatScreen.
//

import SwiftUI
import UIKit

/// Шапка экрана контакта.
struct ContactChatHeader: View {
    /// Имя.
    let name: String
    /// Инициалы.
    let initials: String
    /// Фото собеседника; nil — инициалы.
    var image: UIImage?
    /// Подпись под именем; `nil` — без неё.
    let subtitle: String?
    /// Подсказка VoiceOver («Инфо»).
    let infoLabel: String
    /// Таймер исчезающих включён — у имени значок ⏱ (C-0068).
    var disappearing: Bool = false
    /// Касание — «Инфо».
    let onTap: () -> Void

    /// Значок таймера: имени в ките (`InlySymbol`) пока нет, поэтому держим строку здесь, а не во вью (R3);
    /// в ленте тот же символ — `ChatMessageRow.timerSymbol`.
    static let timerSymbol = "timer"

    /// Аватар и две строки.
    var body: some View {
        Button(action: onTap) {
            HStack(spacing: InlySpacing.s) {
                InlyAvatar(initials: initials, size: InlySize.avatarSmall, image: image)
                VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                    HStack(spacing: InlySpacing.xxs) {
                        Text(name).inlyFont(.subheadlineEmphasized).lineLimit(1)
                        if disappearing {
                            Image(systemName: Self.timerSymbol)
                                .inlyFont(.caption2)
                                .foregroundStyle(InlyColor.textSecondary)
                                .accessibilityLabel(L10n.Chat.disappearTitle)
                        }
                    }
                    if let subtitle {
                        // Длинное название языка («Говорит на: Испанский») переносится, а не обрезается многоточием (ERR-0292).
                        // Место под подпись занимает одна строка, вторая свисает вниз: имя остаётся там же, где при одной строке.
                        Text(subtitle).inlyFont(.caption2).lineLimit(1).hidden()
                            .overlay(alignment: .topLeading) {
                                Text(subtitle).inlyFont(.caption2).foregroundStyle(InlyColor.textSecondary)
                                    .lineLimit(2).minimumScaleFactor(0.85).fixedSize(horizontal: false, vertical: true)
                            }
                    }
                }
            }
        }
        .buttonStyle(.plain)
        .accessibilityHint(infoLabel)
    }
}

#if DEBUG
#Preview("Шапка контакта") {
    ContactChatHeader(name: String("Anna Petrova"), initials: String("AP"), subtitle: String("Speaks Spanish"),
                      infoLabel: String("Info"), onTap: {})
        .inlyPreviewCanvas()
}
#endif
