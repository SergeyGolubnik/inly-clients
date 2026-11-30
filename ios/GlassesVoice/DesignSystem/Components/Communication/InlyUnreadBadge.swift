//
//  InlyUnreadBadge.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: кружок с числом непрочитанных сообщений (акцентная заливка; больше 99 — «99+»).
//  Зачем: 2.0-B, Ф9 — строка чата «как в WhatsApp»: непрочитанные справа (владелец 12.10).
//  Связи: InlyContactRow, InlyColor.
//

import SwiftUI

/// Число непрочитанных.
struct InlyUnreadBadge: View {
    /// Сколько непрочитанных (> 0).
    let count: Int

    /// Больше этого — «99+».
    static let maxShown = 99

    /// Капсула с числом.
    var body: some View {
        Text(count > Self.maxShown ? Self.maxShown.formatted() + "+" : count.formatted())
            .inlyFont(.caption2Bold)
            .monospacedDigit()
            .foregroundStyle(InlyColor.onAccent)
            .padding(.horizontal, InlySpacing.badgeHorizontal)
            .frame(minWidth: InlySize.unreadBadge, minHeight: InlySize.unreadBadge)
            .background(InlyColor.accent, in: Capsule())
    }
}

#if DEBUG
#Preview("Непрочитанные") {
    HStack(spacing: InlySpacing.s) {
        InlyUnreadBadge(count: 1)
        InlyUnreadBadge(count: 12)
        InlyUnreadBadge(count: 140)
    }
    .inlyPreviewCanvas()
}
#endif
