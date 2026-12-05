//
//  GroupsBackend.swift
//  Inly · Группы
//
//  Что делает: протокол маршрутов `/v1/groups*` (C-0051, protocol/groups.md).
//  Зачем: GroupsService работает с протоколом, тесты — с фейком.
//  Связи: HTTPGroupsBackend; аналог на Android — GroupsBackend.kt.
//

import Foundation

/// Группы на сервере.
@MainActor
protocol GroupsBackend: AnyObject {
    /// `GET /v1/groups/{id}` — группа и участники.
    func get(_ id: String) async throws -> GroupEntry
    /// `GET /v1/groups` — id моих групп.
    func list() async throws -> [String]
    /// Любой маршрут `/v1/groups*`: тело ответа; отказ — GroupFailure.
    func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any]
}
