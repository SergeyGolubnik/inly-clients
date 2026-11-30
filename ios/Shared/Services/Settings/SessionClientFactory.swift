//
//  SessionClientFactory.swift
//  Inly · Настройки: фабрика клиентов
//
//  Что делает: создаёт `BackendSessionClient` на текущий адрес: свой адрес разработчика из настроек или адрес
//  подписанного конфига (`ServerDirectory`, C-0010); сетевой сбой клиента переключает каталог на следующий адрес.
//  Зачем: раньше это был метод настроек; фабрика отделяет хранение значений от создания клиентов (ADR-0009).
//  Связи: AppSettings, ServerDirectory, SessionClientMaking, BackendSessionClient, AppContainer.
//

import Foundation

/// Фабрика клиентов сервера по настройкам.
@MainActor
struct SessionClientFactory: SessionClientMaking {
    /// Настройки, из которых берутся сервер и токен.
    let settings: AppSettings
    /// Адреса из подписанного конфига.
    var directory: ServerDirectory = .shared

    /// Клиент сервера на текущий адрес.
    func makeBackendClient() -> BackendSessionClient? {
        if let url = settings.developerBackendURL {
            return BackendSessionClient(baseURL: url, appToken: settings.trimmedAppToken)
        }
        var client = BackendSessionClient(baseURL: directory.activeURL, appToken: settings.trimmedAppToken)
        client.onNetworkFailure = { [directory] url in Task { @MainActor in directory.reportNetworkFailure(url) } }
        return client
    }
}
