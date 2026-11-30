//
//  TechnicalDetails.swift
//  Inly · Ядро
//
//  Что делает: решает, показывать ли на экранах технические строки — ключ сессии, маршрут звука, статистику перевода.
//  Зачем: владелец 19.10 — «убери техническую информацию»: в Release — никогда, в DEBUG — только с `-developer`,
//  чтобы и Debug-сборка на телефоне владельца выглядела как магазинная.
//  Связи: LaunchArgument, ConversationViewModel (ключ сессии, «Гарнитура»), TranslatorViewModel.
//

import Foundation

/// Технические строки на экранах.
enum TechnicalDetails {
    /// Показывать: только DEBUG с аргументом запуска `-developer`.
    static var isVisible: Bool {
        #if DEBUG
        LaunchArgument.developer.isPresent
        #else
        false
        #endif
    }
}
