//
//  CallBackendProviding.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: всё, что CallEngine берёт у сервера: создать звонок, ответить/отклонить/положить, токен для реле,
//  ICE-серверы видео; боевая реализация — BackendCallService.
//  Зачем: CallEngine тестируется на фейке без сети (FakeCallBackend).
//  Связи: BackendSessionClient+Calls, CallEngine.
//

import Foundation

/// Сервер звонков для движка.
@MainActor
protocol CallBackendProviding: AnyObject {
    /// Создаёт исходящий звонок; отказ — `CallFailure`.
    func createCall(_ request: CallRequest) async throws -> CallTicket
    /// Отвечает на входящий (контакт) или на ссылку, открытую в приложении; адрес реле.
    func answerCall(id: String) async throws -> URL
    /// Отклоняет до ответа (повторять безопасно; ошибки не важны).
    func declineCall(id: String) async
    /// Кладёт трубку (повторять безопасно; ошибки не важны).
    func hangupCall(id: String) async
    /// Состояние звонка на сервере (входящий: ещё звонит ли).
    func callState(id: String) async throws -> CallServerState
    /// Токен устройства для подпротокола реле.
    func relayToken() async throws -> String
    /// ICE-серверы видео звонка (`GET /v1/calls/:id/ice_servers`, план 2026-10-17-video-calls).
    func iceServers(callID: String) async throws -> VideoIceConfig
}
