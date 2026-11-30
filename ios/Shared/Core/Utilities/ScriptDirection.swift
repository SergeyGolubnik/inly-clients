//
//  ScriptDirection.swift
//  Inly · Ядро: утилиты
//
//  Что делает: определяет направление письма абзаца по первой букве: иврит и арабское письмо — справа налево,
//  остальные — слева направо.
//  Зачем: реплики переводчика и фраза для собеседника бывают на другом письме, чем интерфейс (арабская реплика в
//  русском интерфейсе, английская — в арабском); абзац выравнивается и ставит знаки препинания по своему письму,
//  а не по языку интерфейса (интерфейс на 21 языке, 07.10).
//  Связи: TranslatorViewModel (строки субтитров, текст для собеседника), View.inlyParagraphDirection (кит).
//

import Foundation

/// Направление письма текста.
enum ScriptDirection {
    /// Диапазоны букв письма справа налево: иврит, арабское письмо с сирийским и таана, формы представления.
    private static let rightToLeftRanges: [ClosedRange<UInt32>] = [0x0590...0x08FF, 0xFB1D...0xFDFF, 0xFE70...0xFEFF]

    /// Пишется ли текст справа налево: решает первая буква (правило Unicode P2); без букв — слева направо.
    static func isRightToLeft(_ text: String) -> Bool {
        // Первая буква текста (цифры и знаки направления не задают).
        guard let first = text.unicodeScalars.first(where: { $0.properties.isAlphabetic }) else { return false }
        return rightToLeftRanges.contains { $0.contains(first.value) }
    }
}
