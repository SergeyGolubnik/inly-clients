//
//  SessionClientMaking.swift
//  Inly · Настройки: фабрика клиентов
//
//  Что делает: протокол фабрики клиента сервера Inly.
//  Зачем: сервисы получают фабрику через init; в DEBUG `-stubBackend`, превью и тестах подставляется фабрика без сети
//  (ADR-0009).
//  Связи: SessionClientFactory (настоящая), StubSessionClientFactory (DEBUG), BackendSessionClient, AppContainer.
//

import Foundation

/// Фабрика клиента сервера.
@MainActor
protocol SessionClientMaking {
    /// Клиент сервера или `nil`, если настроек не хватает.
    func makeBackendClient() -> BackendSessionClient?
}
