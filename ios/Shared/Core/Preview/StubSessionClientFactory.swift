//
//  StubSessionClientFactory.swift
//  Inly · Ядро: превью и тесты (DEBUG)
//
//  Что делает: фабрика клиента сервера без сети — клиента нет, любой запрос в UI-тестах и превью упирается в
//  «сервер не настроен».
//  Зачем: `-stubBackend` (UI-тесты) и превью не должны ходить в прод-бэкенд.
//  Связи: SessionClientMaking, AppContainer (`-stubBackend`, превью).
//

#if DEBUG
import Foundation

/// Фабрика без сети (DEBUG).
@MainActor
struct StubSessionClientFactory: SessionClientMaking {
    /// Клиента нет: заглушка не ходит в сеть.
    func makeBackendClient() -> BackendSessionClient? { nil }
}
#endif
