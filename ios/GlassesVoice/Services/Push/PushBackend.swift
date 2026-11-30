//
//  PushBackend.swift
//  Inly · Пуш-уведомления
//
//  Что делает: сервер пушей для приложения — профиль устройства (токен, разрешение, согласие, язык, регион, часовой
//  пояс) и касания пушей.
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018); протокол — чтобы тесты `PushService` шли без сети.
//  Связи: BackendSessionClient+Push (реализация), PushService, FakePushBackend (тесты).
//

import Foundation

/// Сервер пушей.
protocol PushBackend {
    /// Отправляет профиль устройства (`POST /v1/push/register`).
    func registerPush(_ body: [String: Any]) async throws
    /// Отмечает касание пуша (`POST /v1/push/opened`).
    func pushOpened(sendID: String) async throws
}
