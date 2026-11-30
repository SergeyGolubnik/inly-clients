//
//  LocalizationTests.swift
//  Inly · Тесты локализации
//
//  Что делает: проверяет файлы строк всех языков в собранном приложении — одинаковый набор ключей и аргументов,
//  непустые значения, синхронность сгенерированного L10n, формы множественного числа, откат на английский.
//  Зачем: новый язык добавляется файлом (ADR-0009) — ошибка в переводе должна падать тестом, а не показываться
//  пользователю сырым ключом или обрезанной фразой.
//  Связи: читает xx.lproj из пакета приложения (тестовый хост), L10n.swift, Localizer.swift.
//

import XCTest
@testable import GlassesVoice

/// Проверки таблиц строк (`Localizable`, `InfoPlist`, `AppShortcuts`) во всех языках приложения.
final class LocalizationTests: XCTestCase {
    /// Языки интерфейса, которые приложение обязано поставлять: все языки переводчика (владелец 07.10); pt — один
    /// бразильский перевод (pt-PT получает его же), китайский — упрощённый и традиционный. Общий список для тестов.
    static let appLanguages = ["de", "en", "ru"]

    /// Языки, которые приложение реально поставляет (папки xx.lproj в пакете), без служебной `Base`.
    private var languages: [String] { Bundle.main.localizations.filter { $0 != "Base" }.sorted() }

    /// Таблица строк языка как словарь «ключ → значение».
    private func table(_ name: String, _ language: String, type: String = "strings") -> [String: Any]? {
        guard let path = Bundle.main.path(forResource: name, ofType: type, inDirectory: nil, forLocalization: language) else { return nil }
        return NSDictionary(contentsOfFile: path) as? [String: Any]
    }

    /// Подпись аргументов строки: тип каждого аргумента по его позиции (`%@` → @, `%lld` → lld).
    private func signature(_ value: String) -> [String] {
        let regex = try! NSRegularExpression(pattern: "%(?:(\\d+)\\$)?(@|lld|ld|d)")
        var byPosition: [Int: String] = [:]
        var automatic = 0
        for match in regex.matches(in: value, range: NSRange(value.startIndex..., in: value)) {
            automatic += 1
            let position = Range(match.range(at: 1), in: value).flatMap { Int(value[$0]) } ?? automatic
            let type = Range(match.range(at: 2), in: value).map { String(value[$0]) } ?? ""
            byPosition[position] = type == "@" ? "@" : "lld"
        }
        return byPosition.keys.sorted().map { byPosition[$0]! }
    }

    /// В пакете языки интерфейса de + en + ru (C-0020, ADR-044) и ни одного лишнего, английский — язык разработки.
    func testShipsEveryLanguageWithEnglishAsDevelopment() {
        XCTAssertEqual(Bundle.main.developmentLocalization, "en")
        XCTAssertEqual(languages, Self.appLanguages)
    }

    /// Каждый язык содержит ровно те же ключи, что английский, и ни одного пустого значения.
    func testEveryLanguageHasTheEnglishKeys() throws {
        let english = try XCTUnwrap(table("Localizable", "en"))
        for language in languages {
            let other = try XCTUnwrap(table("Localizable", language), "нет Localizable.strings в \(language)")
            XCTAssertEqual(Set(other.keys).subtracting(english.keys), [], "\(language): лишние ключи")
            XCTAssertEqual(Set(english.keys).subtracting(other.keys), [], "\(language): нет перевода")
            for (key, value) in other {
                let text = value as? String ?? ""
                XCTAssertFalse(text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, "\(language): пусто \(key)")
                XCTAssertEqual(text, text.trimmingCharacters(in: .whitespaces), "\(language): пробел по краям \(key)")
            }
        }
    }

    /// Аргументы (`%@`, `%lld`, их позиции) во всех языках совпадают с английскими — иначе падение формата.
    func testFormatArgumentsMatchEnglish() throws {
        let english = try XCTUnwrap(table("Localizable", "en"))
        for language in languages {
            let other = try XCTUnwrap(table("Localizable", language))
            for (key, value) in english {
                guard let translated = other[key] as? String else { continue }
                XCTAssertEqual(signature(translated), signature(value as? String ?? ""), "\(language): аргументы \(key)")
            }
        }
    }

    /// Сгенерированный L10n знает ровно ключи английской таблицы (генератор запущен после правки).
    func testGeneratedAccessorsMatchTheEnglishTable() throws {
        let english = try XCTUnwrap(table("Localizable", "en"))
        XCTAssertEqual(Set(L10n.allKeys), Set(english.keys), "запустите Scripts/l10n-generate.py")
        let plurals = try XCTUnwrap(table("Localizable", "en", type: "stringsdict"))
        XCTAssertEqual(Set(L10n.pluralKeys), Set(plurals.keys))
    }

    /// Наборы ключей множественного числа (`Localizable.stringsdict`) во всех языках совпадают с английским.
    func testPluralKeysMatchEnglish() throws {
        let english = try XCTUnwrap(table("Localizable", "en", type: "stringsdict"))
        for language in languages {
            let other = try XCTUnwrap(table("Localizable", language, type: "stringsdict"), "нет stringsdict в \(language)")
            XCTAssertEqual(Set(other.keys), Set(english.keys), "\(language): набор множественных ключей")
        }
    }

    /// Нет перевода в текущем языке — показывается английский текст, а не ключ.
    func testMissingTranslationFallsBackToEnglish() throws {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent("L10nFallback-\(UUID().uuidString).bundle/de.lproj")
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        try #""only.here" = "nur hier";"#.write(to: folder.appendingPathComponent("Localizable.strings"), atomically: true, encoding: .utf8)
        let partial = try XCTUnwrap(Bundle(path: folder.path))
        let englishPath = try XCTUnwrap(Bundle.main.path(forResource: "en", ofType: "lproj"))
        let english = try XCTUnwrap(Bundle(path: englishPath))
        XCTAssertEqual(Localizer.resolve("only.here", table: "Localizable", primary: partial, fallback: english), "nur hier")
        XCTAssertEqual(Localizer.resolve("common.action.cancel", table: "Localizable", primary: partial, fallback: english), "Cancel")
        XCTAssertEqual(Localizer.resolve("no.such.key", table: "Localizable", primary: partial, fallback: english), "no.such.key")
    }

    /// Тексты системных запросов доступа и фразы Siri есть в каждом языке; фразы содержат имя приложения.
    func testInfoPlistAndShortcutPhrasesAreLocalized() throws {
        let infoEnglish = try XCTUnwrap(table("InfoPlist", "en"))
        let phrasesEnglish = try XCTUnwrap(table("AppShortcuts", "en"))
        for language in languages {
            let info = try XCTUnwrap(table("InfoPlist", language), "нет InfoPlist.strings в \(language)")
            XCTAssertEqual(Set(info.keys), Set(infoEnglish.keys), "\(language): InfoPlist")
            let phrases = try XCTUnwrap(table("AppShortcuts", language), "нет AppShortcuts.strings в \(language)")
            XCTAssertEqual(Set(phrases.keys), Set(phrasesEnglish.keys), "\(language): фразы Siri")
            for value in phrases.values { XCTAssertTrue((value as? String ?? "").contains("${applicationName}"), "\(language): \(value)") }
        }
    }
}
