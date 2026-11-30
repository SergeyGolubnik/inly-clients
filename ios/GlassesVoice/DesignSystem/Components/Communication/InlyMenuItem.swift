//
//  InlyMenuItem.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: пункт меню кнопки кита: подпись (уже локализована), символ и действие.
//  Зачем: Ф9b — меню «скрепки» открывается у самой кнопки (системное меню), а не листом вверху экрана.
//  Связи: InlyComposer (`attachMenu`), ContactChatScreen.
//

import Foundation

/// Пункт меню.
struct InlyMenuItem: Identifiable {
    /// Подпись (она же id).
    let title: String
    /// Символ SF.
    let symbol: String
    /// Действие.
    let action: () -> Void

    /// Id для ForEach.
    var id: String { title }
}
