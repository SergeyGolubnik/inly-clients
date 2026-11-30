//
//  PushTextKeysTests.swift
//  Inly · Тесты
//
//  Что делает: проверяет, что у каждого ключа серверного пуша (`PushTextKeys`) есть текст на каждом языке приложения
//  и что это не сам ключ.
//  Зачем: ERR-0207 (12.10) — пуш «Пропущенный звонок» показывал «push.call.missed»: сервер шлёт `loc-key`, а строки
//  в приложении не было.
//  Связи: PushTextKeys, Shared/Resources/Localization, backend/lib/call-push.mjs.
//

import XCTest
@testable import GlassesVoice

/// Тексты серверных пушей на всех языках.
final class PushTextKeysTests: XCTestCase {
    /// Каждый ключ переведён в каждой папке `xx.lproj` приложения.
    func testEveryServerPushKeyIsLocalizedInEveryLanguage() throws {
        // Папки языков в пакете приложения.
        let languages = Bundle.main.localizations.filter { $0 != "Base" }
        XCTAssertEqual(Set(languages), ["de", "en", "ru"])
        for language in languages {
            let path = try XCTUnwrap(Bundle.main.path(forResource: language, ofType: "lproj"), language)
            let bundle = try XCTUnwrap(Bundle(path: path))
            for key in PushTextKeys.all {
                let text = bundle.localizedString(forKey: key, value: "", table: nil)
                XCTAssertFalse(text.isEmpty || text == key, "\(language): \(key)")
            }
        }
    }
}
