//
//  GroupCallsBackend.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: маршруты групповых звонков сервера (protocol/group-calls.md): старт или вход в идущий, вход по пушу и
//  баннеру, отказ, выход, идущий звонок группы — протокол для менеджера и фейка тестов.
//  Зачем: менеджер звонков и тесты не знают об HTTP (в тестах — фейк).
//  Связи: BackendSessionClient (+Calls: токен устройства, повтор после 401), GroupCallManager, GroupCallRinger.
//

import Foundation

/// Сервер групповых звонков.
@MainActor
protocol GroupCallsBackend: AnyObject {
    /// Начать звонок в группе или войти в идущий (`POST /v1/groups/{id}/calls`).
    func start(groupID: String, clientID: String, video: Bool) async throws -> GroupCallJoin
    /// Войти в звонок (`POST /v1/group-calls/{id}/join`).
    func join(callID: String) async throws -> GroupCallJoin
    /// Не пойду (`…/decline`): звон гаснет на моих устройствах.
    func decline(callID: String) async
    /// Вышел (`…/leave`).
    func leave(callID: String) async
    /// Идущий звонок группы (`GET /v1/groups/{id}/calls/active`); nil — нет.
    func active(groupID: String) async throws -> GroupCallInfo?
}
