//
//  CallEngine+Incoming.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: входящий звонок от контакта — VoIP-пуш (сразу в CallKit: имя из своей метки, «Сова (проверка связи)»
//  или «Inly») или касание обычного пуша без CallKit (экран ответа в приложении); пока звонит — раз в 2 с спрашивает
//  сервер, не передумал ли звонящий; «Ответить» / «Отклонить». Пуш, пришедший во время звонка, — «занято».
//  Зачем: план «Общение», фаза 5 (сценарии 5 и 7): iOS 13+ завершает приложение, если VoIP-пуш не закончился звонком в
//  CallKit, поэтому о любом VoIP-пуше система узнаёт сразу, даже если звонок уже не нужен.
//  Связи: CallEngine, CallIncomingPush, CallSystemUI, VoIPPushService, PushService (касание), CallBackendProviding.
//

import Foundation

/// Входящий от контакта: VoIP-пуш, касание обычного пуша, ответ и отказ.
extension CallEngine {
    /// VoIP-пуш: сообщить CallKit сразу, затем ждать ответа; `completion` — завершение обработки пуша PushKit.
    func receiveVoIP(_ push: CallIncomingPush?, completion: @escaping () -> Void) {
        guard let systemUI else { return completion() }
        guard let push else {
            // Пуш без звонка: системе всё равно нужен звонок — показать и тут же закончить.
            let id = UUID()
            systemUI.reportIncoming(id: id, name: L10n.Call.incomingUnknownName, handle: nil) { _ in
                systemUI.reportEnded(id: id, reason: .error)
                completion()
            }
            return
        }
        // Имя на системном экране.
        let name = incomingName(push)
        if phase.isLive {
            // Уже идёт звонок: сообщить и закончить «занято»; сервер узнает отказ.
            log.note(.talk, "звонок: входящий \(push.callID.prefix(8)) во время звонка — занято")
            systemUI.reportIncoming(id: push.uuid, name: name, handle: push.contactID) { _ in
                systemUI.reportEnded(id: push.uuid, reason: .busy)
                completion()
            }
            Task { await backend.declineCall(id: push.callID) }
            return
        }
        reset(role: .callee)
        incoming = push
        startsWithVideo = push.video
        system = systemUI
        callUUID = push.uuid
        phase = .incoming
        log.note(.talk, "звонок: входящий \(push.callID.prefix(8)) (CallKit)")
        systemUI.reportIncoming(id: push.uuid, name: name, handle: push.contactID) { [weak self] error in
            if error != nil, let self, self.callUUID == push.uuid, self.phase == .incoming {
                // Система не показала звонок (не беспокоить, уже звонок) — звонящему «не отвечает» без ожидания.
                self.system = nil
                self.declineIncoming()
            }
            completion()
        }
        if push.video { systemUI.reportVideo(id: push.uuid, hasVideo: true) }
        watchIncoming(callID: push.callID)
    }

    /// Касание обычного пуша звонка (без CallKit): звонок ещё звонит — экран ответа в приложении.
    func receiveAlert(callID: String) async {
        guard !phase.isLive else { return }
        // Состояние звонка на сервере.
        guard let state = try? await backend.callState(id: callID), state.state == "ringing" || state.state == "created" else {
            log.note(.talk, "звонок: касание пуша — звонок \(callID.prefix(8)) уже не звонит")
            return
        }
        guard !phase.isLive else { return }
        reset(role: .callee)
        incoming = CallIncomingPush(callID: callID, contactID: state.contactID, video: state.isVideo)
        startsWithVideo = state.isVideo
        phase = .incoming
        log.note(.talk, "звонок: входящий \(callID.prefix(8)) по касанию пуша")
        watchIncoming(callID: callID)
    }

    /// «Ответить» (система или экран приложения); false — ответ не удался.
    func answerIncoming() async -> Bool {
        guard phase == .incoming, let incoming else { return false }
        incomingWatch?.cancel()
        incomingWatch = nil
        phase = .starting
        return await connectAnswer(callID: incoming.callID)
    }

    /// «Отклонить» входящий: сервер — `decline`, звонящий слышит «отклонил».
    func declineIncoming() {
        guard phase == .incoming, let incoming else { return }
        log.note(.talk, "звонок: входящий \(incoming.callID.prefix(8)) отклонён")
        Task { await backend.declineCall(id: incoming.callID) }
        finish(.declined, local: true)
    }

    /// Пока входящий звонит: раз в 2 с — состояние сервера; звонящий передумал или время вышло — конец (как пропущенный).
    func watchIncoming(callID: String) {
        incomingWatch?.cancel()
        incomingWatch = Task { @MainActor [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 2_000_000_000)
                guard let self, !Task.isCancelled, self.phase == .incoming else { return }
                // Состояние на сервере (ошибка сети — спросить в следующий раз).
                guard let state = try? await self.backend.callState(id: callID), self.phase == .incoming else { continue }
                if state.state == "ended" || state.state == "failed" {
                    self.log.note(.talk, "звонок: входящий \(callID.prefix(8)) закончился до ответа (\(state.reason ?? "?"))")
                    self.finish(CallEndReason.from(server: state.reason))
                    return
                }
            }
        }
    }

    /// Входящий принят на другом устройстве учётной записи (кадр `call_answered_elsewhere`, C-0040): гаснет сразу,
    /// CallKit закрывает его как «принят на другом устройстве», экрана конца нет.
    func endAnsweredElsewhere(callID: String) {
        guard phase == .incoming, incoming?.callID == callID else { return }
        log.note(.talk, "звонок: входящий \(callID.prefix(8)) принят на другом устройстве")
        incomingWatch?.cancel()
        incomingWatch = nil
        finish(.answeredElsewhere)
        dismissEnded()
    }

    /// Имя входящего: метка контакта или «Inly».
    func incomingName(_ push: CallIncomingPush) -> String {
        return push.contactID.flatMap(contactLabel) ?? L10n.Call.incomingUnknownName
    }
}
