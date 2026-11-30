//
//  InlySwipeAction.swift
//  Inly · Кит / Управление
//
//  Что делает: одно действие свайпа строки — подпись, значок, тон кнопки и что сделать.
//  Зачем: 2.0-B, Ф9c — строка чата «как в WhatsApp»: закрепить, без звука, архив, удалить (владелец 12.10).
//  Связи: InlySwipeRow (показывает), CommunicationContactsSection (собирает действия чата).
//

import SwiftUI

/// Действие свайпа строки.
struct InlySwipeAction: Identifiable {
    /// Тон кнопки.
    enum Role {
        /// Серая кнопка («Без звука», «В архив»).
        case neutral
        /// Акцентная кнопка («Закрепить»).
        case accent
        /// Красная кнопка («Удалить»).
        case destructive
    }

    /// Подпись (уже локализована вызывающим).
    let title: String
    /// SF Symbol из кита.
    let symbol: String
    /// Тон кнопки.
    var role: Role = .neutral
    /// Что сделать по касанию.
    let action: () -> Void

    /// Id — значок и подпись (в одной строке не повторяются).
    var id: String { symbol + title }

    /// Заливка кнопки по тону.
    var background: Color {
        switch role {
        case .neutral: return InlyColor.swipeNeutral
        case .accent: return InlyColor.accent
        case .destructive: return InlyColor.error
        }
    }

    /// Цвет подписи и значка по тону.
    var foreground: Color {
        role == .accent ? InlyColor.onAccent : InlyColor.swipeForeground
    }
}
