//
//  AppSettingsTests.swift
//  Inly · Юнит-тесты: настройки
//
//  Что делает: проверяет настройки приложения — адрес сервера и режим «без токена» (T-14), продуктовый адрес по
//  умолчанию и то, что секрет пишется в хранилище только явным сохранением и один раз на значение (ERR-0014).
//  Зачем: Inly без ИИ и биллинга (ADR-025) — в настройках остались адрес сервера, токен владельца и тема; ключа
//  OpenAI, режимов ассистента, порога микрофона и инструкций больше нет.
//  Связи: AppSettings, SessionClientFactory, InMemorySecureStore, BackendSessionClient, StorageKeys.
//

import XCTest
@testable import GlassesVoice

/// Настройки приложения.
@MainActor
final class AppSettingsTests: XCTestCase {
    /// Хранилище секретов теста.
    private var secrets = InMemorySecureStore()

    /// Настройки на свежем наборе UserDefaults и секретах в памяти; набор удаляется после теста.
    private func freshSettings() throws -> AppSettings {
        // Имя набора теста.
        let suiteName = "AppSettingsTests.\(UUID().uuidString)"
        // Набор UserDefaults теста.
        let suite = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        addTeardownBlock { suite.removePersistentDomain(forName: suiteName) }
        secrets = InMemorySecureStore()
        return AppSettings(defaults: suite, secureStore: secrets)
    }

    /// Адрес сервера проверяется; без токена владельца устройство регистрируется само (T-14).
    func testBackendURLIsValidated() throws {
        // Настройки теста.
        let settings = try freshSettings()
        // Фабрика клиентов по этим настройкам.
        let factory = SessionClientFactory(settings: settings)
        settings.backendURLString = "glasses.example.com"
        XCTAssertNil(settings.backendURL)
        settings.backendURLString = " https://api.example.com "
        XCTAssertEqual(settings.backendURL?.host, "api.example.com")
        XCTAssertEqual(factory.makeBackendClient()?.usesDeviceToken, true)
        settings.updateAppToken("secret")
        XCTAssertTrue(settings.hasOwnerToken, "the owner's token is stored")
        XCTAssertEqual(factory.makeBackendClient()?.usesDeviceToken, false, "the owner's APP_TOKEN")
    }

    /// По умолчанию — продуктовый сервер (T-16); стёртый адрес возвращается к нему.
    func testDefaultsToTheProductBackend() throws {
        // Имя набора теста.
        let suiteName = "AppSettingsTests.\(UUID().uuidString)"
        // Набор UserDefaults теста (общий для двух экземпляров).
        let suite = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defer { suite.removePersistentDomain(forName: suiteName) }
        // Настройки на этом наборе.
        let settings = AppSettings(defaults: suite, secureStore: InMemorySecureStore())
        XCTAssertEqual(settings.backendURL?.host, "inly.chat", "T-16: the product backend by default")
        settings.backendURLString = ""
        // Настройки после «перезапуска».
        let migrated = AppSettings(defaults: suite, secureStore: InMemorySecureStore())
        XCTAssertEqual(migrated.backendURL?.host, "inly.chat", "an emptied URL falls back to the product backend")
        // Адрес до 2.0 (любой https) уходит на боевой, локальный сервер разработчика (http) остаётся (владелец 12.10).
        suite.set("https://inly.chat", forKey: StorageKeys.Defaults.liveBackendURL)
        XCTAssertEqual(AppSettings(defaults: suite, secureStore: InMemorySecureStore()).backendURL?.host, "inly.chat")
        suite.set("http://192.168.1.10:8799", forKey: StorageKeys.Defaults.liveBackendURL)
        XCTAssertEqual(AppSettings(defaults: suite, secureStore: InMemorySecureStore()).backendURLString, "http://192.168.1.10:8799")
    }

    /// ERR-0014: секрет пишется в хранилище только явным сохранением, один раз на значение (ввод в поле копится в
    /// черновике экрана и сохраняется по «Готово»/уходу с поля).
    func testSecretsAreWrittenOncePerCommittedValue() throws {
        // Настройки теста.
        let settings = try freshSettings()
        XCTAssertEqual(secrets.writes, 0, "reading settings writes nothing")
        settings.updateAppToken("owner-token")
        settings.updateAppToken("owner-token")
        XCTAssertEqual(secrets.writes, 1, "the same value is not written again")
        XCTAssertEqual(secrets.string(for: StorageKeys.Keychain.appToken), "owner-token")
        settings.updateAppToken("")
        XCTAssertNil(secrets.string(for: StorageKeys.Keychain.appToken), "an emptied token is deleted")
        // Настройки, прочитавшие сохранённый ключ.
        let reread = AppSettings(defaults: .init(suiteName: "AppSettingsTests.reread")!, secureStore: secrets)
        XCTAssertEqual(reread.appToken, "")
    }
}
