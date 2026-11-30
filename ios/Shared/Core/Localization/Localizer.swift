//
//  Localizer.swift
//  Inly · Локализация
//
//  Что делает: достаёт строку по ключу из xx.lproj текущего языка интерфейса; если перевода нет — берёт английскую
//  (en.lproj), а не показывает сырой ключ; подставляет аргументы и формы множественного числа.
//  Зачем: единственная точка чтения строк для сгенерированного L10n (ADR-0009); встроенные средства Foundation
//  (Bundle, String(format:), .stringsdict) — новый язык = новая папка xx.lproj, без правки кода. Тексты для модели
//  (`L10n.Prompt.*`, ADR-0010) идут на том же языке, что и интерфейс.
//  Связи: L10n.swift; `string(_:language:)` и `bundledLanguages` — InstructionsMigration (тексты всех языков) и
//  тесты; `languageCode` — журнал движков («язык инструкций»); таблицы — Shared/Resources/Localization/<язык>.lproj.
//

import Foundation

/// Чтение локализованных строк с откатом на английский.
enum Localizer {
    /// Имя таблицы строк интерфейса (`Localizable.strings` / `Localizable.stringsdict`).
    static let table = "Localizable"

    /// Маркер «ключа нет в таблице текущего языка»: символ, которого не бывает в переводах.
    private static let missingMarker = "\u{FFFF}"

    /// Пакет с английскими строками — запасной источник, когда в текущем языке нет ключа.
    private static let fallbackBundle: Bundle = Bundle.main.path(forResource: "en", ofType: "lproj").flatMap(Bundle.init(path:)) ?? .main

    /// Код языка интерфейса, который выбрала система для приложения (первый из поддерживаемых; язык, выбранный для
    /// приложения в Настройках iOS, важнее системного; неподдерживаемый — английский). На нём же тексты для модели.
    static var languageCode: String { Bundle.main.preferredLocalizations.first ?? "en" }

    /// Язык интерфейса как локаль — для названий языков и дат (в том числе дат в ответах инструментов модели).
    static var uiLocale: Locale { Locale(identifier: languageCode) }

    /// Языки интерфейса в пакете (папки xx.lproj без служебной `Base`), по алфавиту.
    static var bundledLanguages: [String] { Bundle.main.localizations.filter { $0 != "Base" }.sorted() }

    /// Строка по ключу: текущий язык → английский → сам ключ (последнее — только если ключа нет нигде).
    static func string(_ key: String, table: String = table) -> String {
        resolve(key, table: table, primary: .main, fallback: fallbackBundle)
    }

    /// Строка по ключу на языке `language` (папка `<language>.lproj` пакета) с откатом на английский — для текстов,
    /// которые сверяются по всем языкам сразу (встроенные инструкции, ADR-0010), и тестов.
    static func string(_ key: String, language: String, table: String = table) -> String {
        // Пакет строк нужного языка; нет такой папки — английский.
        let bundle = Bundle.main.path(forResource: language, ofType: "lproj").flatMap(Bundle.init(path:)) ?? fallbackBundle
        return resolve(key, table: table, primary: bundle, fallback: fallbackBundle)
    }

    /// Порядок поиска строки, вынесенный отдельно для теста отката: сначала `primary`, при отсутствии ключа — `fallback`.
    static func resolve(_ key: String, table: String, primary: Bundle, fallback: Bundle) -> String {
        let value = primary.localizedString(forKey: key, value: missingMarker, table: table)
        if value != missingMarker { return value }
        return fallback.localizedString(forKey: key, value: key, table: table)
    }

    /// Строка с аргументами (`%@`, `%lld`, позиционные `%1$@`) в числовом формате текущего региона.
    static func format(_ key: String, _ arguments: CVarArg...) -> String {
        String(format: string(key), locale: Locale.current, arguments: arguments)
    }

    /// Строка с формой множественного числа по количеству (правила языка — в `Localizable.stringsdict`).
    static func plural(_ key: String, _ count: Int) -> String {
        String.localizedStringWithFormat(string(key), count)
    }
}
