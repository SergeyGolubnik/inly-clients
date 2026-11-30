//
//  FakePushBackend.swift
//  Inly · Тесты
//
//  Что делает: сервер пушей без сети — запоминает отправленные профили и касания; может отказать.
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018) проверяются без сервера и APNs.
//  Связи: PushBackend, PushServiceTests.
//

import Foundation
@testable import GlassesVoice

/// Сервер пушей в памяти.
@MainActor
final class FakePushBackend: PushBackend {
    /// Отправленные профили.
    private(set) var profiles: [[String: Any]] = []
    /// Отмеченные касания.
    private(set) var opened: [String] = []
    /// Отказывать ли в отправке профиля.
    var fails = false

    /// Запоминает профиль (или отказывает).
    func registerPush(_ body: [String: Any]) async throws {
        if fails { throw URLError(.notConnectedToInternet) }
        profiles.append(body)
    }

    /// Запоминает касание.
    func pushOpened(sendID: String) async throws {
        opened.append(sendID)
    }
}
