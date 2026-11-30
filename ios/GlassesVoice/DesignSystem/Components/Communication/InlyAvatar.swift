//
//  InlyAvatar.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: круглый аватар с инициалами (одна-две буквы) на заливке тона; без инициалов — знак Inly.
//  Зачем: у контактов «Общения» нет фото — имя задаёт сам пользователь, аватар строится из него (план §5 сценарий 5).
//  Связи: InlyContactRow, экран звонка, карточка контакта; `InlyTone`, `InlySize.avatar`, `InlyMark`.
//

import SwiftUI
import UIKit

/// Аватар-инициалы.
struct InlyAvatar: View {
    /// Инициалы (уже посчитаны вызывающим); пусто — знак Inly.
    let initials: String
    /// Тон заливки и букв.
    var tone: InlyTone = .accent
    /// Сторона круга.
    var size: CGFloat = InlySize.avatar
    /// Фото профиля (план 2026-10-15-user-avatar); nil — инициалы или знак.
    var image: UIImage?

    /// Круг с инициалами или знаком Inly.
    var body: some View {
        ZStack {
            Circle().fill(tone.color.opacity(InlyOpacity.chipFill))
            if let image {
                Image(uiImage: image)
                    .resizable()
                    .scaledToFill()
                    .frame(width: size, height: size)
                    .clipShape(Circle())
            } else if initials.isEmpty {
                InlyMark(fill: tone.color, size: size * InlyScale.avatarMark)
            } else {
                Text(initials)
                    .font(.system(size: size * InlyScale.avatarInitials, weight: .semibold, design: .rounded))
                    .foregroundStyle(tone.color)
                    .minimumScaleFactor(InlyScale.compactLabel)
            }
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }

    /// Инициалы имени: первые буквы двух первых слов заглавными («Анна Петрова» → «АП»).
    static func initials(of name: String) -> String {
        name.split(whereSeparator: \.isWhitespace).prefix(2).compactMap(\.first).map { String($0).uppercased() }.joined()
    }
}

#if DEBUG
#Preview("Аватар") {
    HStack(spacing: InlySpacing.l) {
        InlyAvatar(initials: InlyAvatar.initials(of: String("Anna Petrova")))
        InlyAvatar(initials: String("M"), tone: .other)
        InlyAvatar(initials: "", size: InlySize.avatarLarge)
    }
    .inlyPreviewCanvas()
}
#endif
