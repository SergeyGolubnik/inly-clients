//
//  FakeCallSystemUI.swift
//  Inly · Тесты звонков
//
//  Что делает: системный звонок без CallKit — запоминает, что движок сообщил системе (исходящий, входящий, соединение,
//  разговор, конец, «Завершить», «Звук выкл.»); отказ исходящего и входящего задаёт тест; «ответ» — сразу.
//  Зачем: CallEngine под CallKit проверяется без CXProvider (план «Общение», фаза 5, §11 `CallKitBridgeTests`).
//  Связи: CallSystemUI; тесты CallEngineSystemTests.
//

import Foundation
@testable import GlassesVoice

/// Системный звонок для тестов.
@MainActor
final class FakeCallSystemUI: GroupCallSystemUI {
    /// Движок.
    weak var delegate: (any CallSystemUIDelegate)?
    /// Что сообщено системе по порядку: «outgoing <имя>», «incoming <имя>», «connecting», «connected», «end request»,
    /// «ended <причина>», «mute on/off».
    private(set) var events: [String] = []
    /// Id звонков в событиях.
    private(set) var ids: [UUID] = []
    /// Система откажет исходящему.
    var refusesOutgoing = false
    /// Система не покажет входящий.
    var refusesIncoming = false

    /// Исходящий.
    func startOutgoing(id: UUID, name: String, handle: String?) async throws {
        if refusesOutgoing { throw CallFailure.network("callkit refused") }
        record("outgoing \(name)", id)
    }
    /// Входящий — сразу (как обязан обработчик VoIP-пуша).
    func reportIncoming(id: UUID, name: String, handle: String?, completion: @escaping (Error?) -> Void) {
        record("incoming \(name)", id)
        completion(refusesIncoming ? CallFailure.network("do not disturb") : nil)
    }
    /// Соединяется.
    func reportConnecting(id: UUID) { record("connecting", id) }
    /// Разговор.
    func reportConnected(id: UUID) { record("connected", id) }
    /// «Завершить» из приложения.
    func requestEnd(id: UUID) { record("end request", id) }
    /// «Звук выкл.» из приложения.
    func requestMute(id: UUID, muted: Bool) { record("mute \(muted ? "on" : "off")", id) }
    /// Удержание из приложения.
    func requestHold(id: UUID, onHold: Bool) { record("hold \(onHold ? "on" : "off")", id) }
    /// Конец не по системе.
    func reportEnded(id: UUID, reason: CallEndReason) { record("ended \(reason.rawValue)", id) }

    /// Метка группового звонка не требует регистрации в системе для тестов.
    func markGroup(_ id: UUID) {}
    /// Ответ из плашки группы.
    func requestGroupAnswer(id: UUID) async throws { record("answer", id) }

    /// Запись события.
    private func record(_ event: String, _ id: UUID) {
        events.append(event)
        ids.append(id)
    }
}
