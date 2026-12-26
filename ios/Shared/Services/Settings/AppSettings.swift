//
//  AppSettings.swift
//  Inly · Настройки
//
//  Что делает: хранит настройки приложения — адрес сервера, токен владельца (в Keychain) и тему оформления; отдаёт
//  адрес сервера проверенным (http/https с хостом).
//  Зачем: один источник настроек для экранов и фабрики клиентов; секрет меняется только явным методом
//  `updateAppToken` (экран сохраняет по «Готово» или уходу с поля, а не на каждый символ).
//  Связи: AppContainer (создаёт), SessionClientFactory, экраны настроек; модели Shared/Models/Settings; StorageKeys,
//  AppLinks, SecureStoring; AppAppearance.
//

import Foundation
import Observation

/// Настройки приложения: адрес сервера, токен владельца и оформление.
@MainActor
@Observable
final class AppSettings {
    /// Адрес сервера Inly строкой, как введён.
    var backendURLString: String {
        didSet { defaults.set(backendURLString, forKey: Keys.liveBackendURL) }
    }
    /// Токен приложения владельца (APP_TOKEN) — в хранилище секретов; меняется через `updateAppToken(_:)`.
    private(set) var appToken: String
    /// Тема оформления iPhone: как в системе (по умолчанию), светлая или тёмная (владелец 16.10).
    var appearance: AppAppearance {
        didSet { defaults.set(appearance.rawValue, forKey: Keys.appearance) }
    }

    /// Режим чтения (C-0126): размер текста.
    var readingTextSize: ReadingTextSize {
        didSet { defaults.set(readingTextSize.rawValue, forKey: Keys.readingTextSize) }
    }
    /// Режим чтения: высокий контраст.
    var readingContrast: Bool {
        didSet { defaults.set(readingContrast, forKey: Keys.readingContrast) }
    }
    /// Режим чтения: жирный текст.
    var readingBold: Bool {
        didSet { defaults.set(readingBold, forKey: Keys.readingBold) }
    }

    /// Хранилище несекретных настроек.
    private let defaults: UserDefaults
    /// Хранилище секретов (Keychain; в тестах и превью — в памяти).
    private let secureStore: any SecureStoring
    /// Ключи хранения настроек (значения — в `StorageKeys`, менять нельзя).
    private typealias Keys = StorageKeys.Defaults
    /// Имена записей Keychain для секретов настроек.
    private typealias SecretKeys = StorageKeys.Keychain

    /// Читает настройки из `defaults` и `secureStore`; отсутствующие — значения по умолчанию.
    init(defaults: UserDefaults = .standard, secureStore: any SecureStoring = KeychainStore()) {
        self.defaults = defaults
        self.secureStore = secureStore
        // Сохранённый адрес сервера (пусто — не задан).
        let storedURL = defaults.string(forKey: Keys.liveBackendURL) ?? ""
        #if DEBUG
        // Сохранённый адрес остаётся, только если это локальный сервер разработчика (http); пустой или любой https —
        // боевой адрес по умолчанию.
        let trimmed = storedURL.trimmingCharacters(in: .whitespacesAndNewlines)
        backendURLString = trimmed.lowercased().hasPrefix("http://") ? storedURL : AppLinks.defaultBackendAddress
        #else
        backendURLString = AppLinks.defaultBackendAddress
        #endif
        appToken = secureStore.string(for: SecretKeys.appToken) ?? ""
        appearance = AppAppearance(rawValue: defaults.string(forKey: Keys.appearance) ?? "") ?? .system
        readingTextSize = ReadingTextSize(rawValue: defaults.string(forKey: Keys.readingTextSize) ?? "") ?? .system
        readingContrast = defaults.bool(forKey: Keys.readingContrast)
        readingBold = defaults.bool(forKey: Keys.readingBold)
    }

    // MARK: - Секреты

    /// Сохраняет токен владельца; одинаковое значение не пишется повторно.
    func updateAppToken(_ value: String) {
        guard value != appToken else { return }
        appToken = value
        secureStore.set(value, for: SecretKeys.appToken)
    }

    // MARK: - Производное состояние

    /// Токен владельца без пробелов по краям.
    var trimmedAppToken: String { appToken.trimmingCharacters(in: .whitespacesAndNewlines) }
    /// Введён ли токен владельца.
    var hasOwnerToken: Bool { !trimmedAppToken.isEmpty }

    /// Адрес сервера, если строка — корректный http(s)-адрес с хостом.
    var backendURL: URL? {
        // Адрес без пробелов по краям.
        let trimmed = backendURLString.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let url = URL(string: trimmed), let scheme = url.scheme?.lowercased(),
              scheme == "https" || scheme == "http", let host = url.host, !host.isEmpty else { return nil }
        return url
    }

    /// Свой адрес разработчика (DEBUG, http) вместо адресов подписанного конфига; `nil` — адрес берёт `ServerDirectory`.
    var developerBackendURL: URL? {
        // Адрес без пробелов по краям.
        let trimmed = backendURLString.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed == AppLinks.defaultBackendAddress ? nil : backendURL
    }
}
