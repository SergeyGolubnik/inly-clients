//
//  InlyRadius.swift
//  Inly · Кит «Sova» · Токены
//
//  Что делает: хранит радиусы скругления кита.
//  Зачем: экраны не пишут числа в `cornerRadius`/`RoundedRectangle` (ADR-0009).
//  Связи: карточка, баннер, снимок, плашки языков, индикатор уровня, иллюстрации онбординга.
//
//  ⚠ Docs/Design.md задаёт карточке 12 и кнопке 14; оставлены текущие значения (20), решает владелец.
//

import CoreGraphics

/// Радиусы скругления (текущие значения из кода, 24.09).
enum InlyRadius {
    /// Столбик индикатора уровня микрофона.
    static let meterBar: CGFloat = 1
    /// Цветная полоска слева от строки перевода.
    static let stripe: CGFloat = 2
    /// Плашка языка в переводчике.
    static let languageChip: CGFloat = 10
    /// Снимок камеры в карточке «Разговора».
    static let capture: CGFloat = 12
    /// Компактная карточка часов.
    static let cardCompact: CGFloat = 12
    /// Встроенный баннер (низкий баланс).
    static let banner: CGFloat = 14
    /// Карточка `.inlyCard()`.
    static let card: CGFloat = 20
    /// Экран телефона на иллюстрации онбординга.
    static let illustrationScreen: CGFloat = 10
    /// Корпус телефона на иллюстрации онбординга.
    static let illustrationDevice: CGFloat = 14
    /// «Облачко» и туловище человечка на иллюстрации онбординга.
    static let illustrationBubble: CGFloat = 18
    /// Пунктирная рамка «кадра» на иллюстрации онбординга.
    static let illustrationFrame: CGFloat = 22
}
