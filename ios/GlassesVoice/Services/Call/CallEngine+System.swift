//
//  CallEngine+System.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: движок звонков — делегат системного звонка (CallKit): ответ, отбой, звук, удержание с системного
//  экрана, гарнитуры, часов и машины; звук звонка — только когда система включила аудиосессию; исходящий через систему
//  и сообщение системе о конце звонка.
//  Зачем: план «Общение», фаза 5 (§4.3): под CallKit кнопки гарнитуры не проходят через AppCommandRouter (иначе
//  двойное завершение), а пайплайн не трогает `setActive`.
//  Связи: CallEngine, CallSystemUI / CallSystemUIDelegate (CallKitBridge), CallEngine+Media, CallEngine+Incoming.
//

import Foundation

/// Движок — получатель действий CallKit; исходящий через систему и сообщение о конце.
extension CallEngine: CallSystemUIDelegate {
    /// «Ответить» в системе.
    func systemAnswer(id: UUID) async -> Bool {
        log.note(.talk, "звонок: «Ответить» в системе (\(id == callUUID ? "свой" : "чужой UUID"), фаза \(phase))")
        guard id == callUUID else { return false }
        return await answerIncoming()
    }

    /// «Завершить» / «Отклонить» в системе.
    func systemEnd(id: UUID) {
        guard id == callUUID, phase.isLive else { return }
        log.note(.talk, "звонок: завершён в системе (экран, гарнитура, часы)")
        hangUp()
    }

    /// «Звук выкл.» в системе.
    func systemMute(id: UUID, muted: Bool) {
        guard id == callUUID else { return }
        if muted != isMuted { log.note(.talk, "звонок: \(muted ? "звук выкл." : "звук вкл.") в системе (экран, гарнитура)") }
        applyMuted(muted)
    }

    /// «Продолжить» после удержания: под CallKit — просьба системе (звук вернётся с `didActivate`), без неё — сразу.
    func resumeFromHold() {
        guard isOnHold else { return }
        log.note(.talk, "звонок: «Продолжить» после удержания")
        if let system, let callUUID { system.requestHold(id: callUUID, onHold: false) } else { setHeld(false) }
    }

    /// Удержание в системе (входящий сотовый).
    func systemHold(id: UUID, onHold: Bool) {
        guard id == callUUID else { return }
        setHeld(onHold)
    }

    /// Система включила аудиосессию звонка.
    func systemAudioActivated() {
        systemAudioActive = true
        startAudioIfReady()
    }

    /// Система выключила аудиосессию звонка.
    func systemAudioDeactivated() {
        systemAudioActive = false
        if audio.isRunning { audio.stop() }
    }

    /// Система сбросила звонки — наш тоже кончается.
    func systemReset() {
        guard phase.isLive else { return }
        system = nil
        callUUID = nil
        hangUp()
    }

    // MARK: - Исходящий и конец

    /// Исходящий через систему (если CallKit включён); отказ системы — звонок идёт без неё.
    func startSystemCall(name: String, contactID: String? = nil) async {
        guard let systemUI, systemUIEnabled() else { return }
        // Id звонка в системе.
        let id = UUID()
        do {
            try await systemUI.startOutgoing(id: id, name: name, handle: contactID)
            system = systemUI
            callUUID = id
        } catch {
            log.note(.talk, "звонок: без CallKit — система не начала звонок (\(error.localizedDescription))")
        }
    }

    /// Сообщение системе о конце звонка — вызвать после `cleanup()` (звук уже остановлен, ERR-0205): положил я —
    /// `requestEnd`, иначе — `reportEnded` с причиной. Система и идентификатор запоминаются до `cleanup()`.
    func systemEndReport(_ reason: CallEndReason, local: Bool) -> () -> Void {
        guard let system, let callUUID else { return {} }
        return { if local { system.requestEnd(id: callUUID) } else { system.reportEnded(id: callUUID, reason: reason) } }
    }
}
