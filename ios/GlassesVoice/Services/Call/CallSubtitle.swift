//
//  CallSubtitle.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: строка субтитров звонка (кто говорил, текст, закончена ли) и сборщик строк из кусков текста:
//  куски одной фразы склеиваются, после паузы `finalAfterMs` строка закрывается и следующая начинается заново.
//  Зачем: план «Общение», §5 сценарии 2–3: субтитры обеих сторон у звонящего и на странице собеседника (кадр
//  `subtitle` реле); куски приходят из реле без признака конца фразы.
//  Связи: CallEngine, CallEngine+Signal; тесты CallSignalTests.
//

import Foundation

/// Строка субтитров.
struct CallSubtitle: Identifiable, Equatable {
    /// Чья речь.
    enum Speaker: String, Equatable {
        /// Моя речь — `dir: out`.
        case me = "out"
        /// Речь собеседника — `dir: in`.
        case peer = "in"
    }

    /// Номер строки.
    let id: Int
    /// Чья речь.
    let speaker: Speaker
    /// Текст строки.
    var text: String
    /// Строка закончена.
    var isFinal: Bool
}
