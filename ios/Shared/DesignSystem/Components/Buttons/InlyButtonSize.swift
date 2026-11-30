//
//  InlyButtonSize.swift
//  Inly · Кит «Sova» · Компоненты · Кнопки
//
//  Что делает: размеры главной кнопки — шрифт, ширина, вертикальный отступ и цвет подписи, как сейчас в экранах.
//  Зачем: шесть копий главной кнопки в коде отличаются шрифтом и отступом; кит воспроизводит каждую точно,
//  чтобы экраны после фазы 4 не изменились.
//  Связи: `InlyPrimaryButtonStyle`.
//

import SwiftUI

/// Размер главной кнопки.
enum InlyButtonSize: CaseIterable, Hashable {
    /// Во всю ширину, `.headline`, +10 pt по вертикали, чёрная подпись: «Начать разговор», «Начать перевод».
    case hero
    /// Во всю ширину, semibold, без доп. отступа: «Согласен» (лист согласия).
    case wide
    /// Во всю ширину, semibold, +6 pt по вертикали: «Далее» в онбординге.
    case tall
    /// По содержимому, semibold, минимум 64 pt: цена пакета в paywall.
    case compact
    /// Во всю ширину, `.headline`, без доп. отступа: «Говорить»/«Стоп» на часах.
    case watch

    /// Размер по умолчанию для платформы: `.hero` на iPhone, `.watch` на часах.
    static var standard: InlyButtonSize {
        #if os(watchOS)
        return .watch
        #else
        return .hero
        #endif
    }

    /// Цвет подписи на акценте: чёрный у `.hero`, цвет фона у остальных (так в текущем коде, сводит владелец).
    var ink: Color {
        self == .hero ? InlyColor.onAccent : InlyColor.onAccentDeep
    }
}
