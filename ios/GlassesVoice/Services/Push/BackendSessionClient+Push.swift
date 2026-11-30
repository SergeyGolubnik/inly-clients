//
//  BackendSessionClient+Push.swift
//  Inly · Пуш-уведомления
//
//  Что делает: запросы пушей к серверу Inly — профиль устройства и касание пуша, с токеном устройства.
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018); сервер хранит профиль для цепочки по дням установки и рассылок
//  по сегментам (`backend/lib/push.mjs`).
//  Связи: BackendSessionClient (`call`), BackendEndpoint, PushBackend, PushService.
//

import Foundation

/// Пуши на сервере Inly.
extension BackendSessionClient: PushBackend {
    /// Отправляет профиль устройства.
    func registerPush(_ body: [String: Any]) async throws {
        _ = try await call("POST", BackendEndpoint.pushRegister, body: body, authorized: true)
    }

    /// Отмечает касание пуша.
    func pushOpened(sendID: String) async throws {
        _ = try await call("POST", BackendEndpoint.pushOpened, body: ["send": sendID], authorized: true)
    }
}
