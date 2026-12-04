//
//  RecoveryCreateStep.swift
//  Inly · Резервная фраза · Создание
//
//  Что делает: перечисляет шаги потока создания фразы — пояснение, показ 12 слов, проверка трёх слов, «Готово».
//  Зачем: шаг — единственное состояние, по которому экран выбирает содержимое (C-0050, Ф4b).
//  Связи: RecoveryCreateViewModel, RecoveryCreateScreen. Аналог на Android — RecoveryStep.kt.
//

import Foundation

/// Шаг потока создания фразы.
enum RecoveryCreateStep: Equatable {
    /// Пояснение, зачем нужны 12 слов.
    case intro
    /// Двенадцать слов сеткой с номерами.
    case words
    /// Проверка трёх случайных слов.
    case check
    /// Фраза записана на сервер.
    case done
}
