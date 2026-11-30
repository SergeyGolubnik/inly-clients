//
//  CallEngine+Signal.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: сигналинг звонка — подключение с токеном устройства, сигналы сервера (состояние, собеседник на связи /
//  на удержании, субтитры собеседника, предупреждения) и обрыв/восстановление сокета.
//  Зачем: план «Общение», фаза 2 (§4.2, §4.4): переходы делает сервер, движок только отражает их. Звук и видео идут
//  в WebRTC, сокет — только сигналинг (C-0029).
//  Связи: CallEngine, CallSignalClient, CallSignal, CallServerState, CallEngine+Media.
//

import Foundation

/// Сигналинг звонка: подключение, сигналы сервера, обрыв.
extension CallEngine {
    /// Подключает сигналинг звонка с токеном устройства.
    func connectSignal(_ url: URL) async throws {
        let token = try await backend.relayToken()
        // Клиент сигналинга этого звонка.
        let signal = makeSignal()
        signal.onSignal = { [weak self] value in self?.handle(value) }
        signal.onLink = { [weak self] link in self?.linkChanged(link) }
        self.signal = signal
        signal.connect(url: url, token: token)
    }

    /// Сигнал сервера.
    func handle(_ signal: CallSignal) {
        switch signal {
        case .hello(_, let state):
            apply(state)
            restoreVideo(state)
        case .state(let state):
            apply(state)
        case .peerJoined:
            peerConnected = true
        case .peerDegraded:
            peerConnected = false
        case .peerHold(let on):
            peerOnHold = on
        case .peerMute:
            break
        case .subtitle(_, let dir, let text, let final):
            // Субтитр от собеседника: его «out» — его речь (для меня), его «in» — моя речь.
            append(CallSubtitle(id: subtitles.count * 2 + 1000, speaker: dir == "out" ? .peer : .me, text: text, isFinal: final))
        case .warning(let kind, let left):
            warning = (kind, left)
        case .error(let code):
            log.note(.talk, "звонок: ошибка сервера \(code)")
        case .chatMessage, .chatSent, .chatFailed:
            guestChat.receive(signal)
        case .video, .sdpOffer, .sdpAnswer, .ice, .keyframe:
            handleVideo(signal)
        }
    }

    /// Состояние сервера → фаза.
    func apply(_ state: CallServerState) {
        switch state.state {
        case "created", "ringing":
            if phase == .starting { phase = .ringing }
        case "active":
            if answeredAt == nil { activate(answeredAt: state.answeredAt) }
        case "ended", "failed":
            finish(CallEndReason.from(server: state.reason))
        default:
            break
        }
    }

    /// Пока связь восстанавливается — раз в 2 с состояние звонка у сервера: последний `state` мог потеряться вместе с
    /// сокетом (ERR-0203, 12.10) — звонок уже закончился → конец сразу, а не через 30 с попыток.
    func watchWhileReconnecting() {
        guard let callID = ticket?.callID else { return }
        reconnectWatch?.cancel()
        reconnectWatch = Task { @MainActor [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 2_000_000_000)
                guard let self, !Task.isCancelled, self.phase == .reconnecting else { return }
                // Состояние на сервере (ошибка сети — спросить в следующий раз).
                guard let state = try? await self.backend.callState(id: callID), self.phase == .reconnecting else { continue }
                if state.state == "ended" || state.state == "failed" {
                    self.log.note(.talk, "звонок: пока связь восстанавливалась, звонок закончился (\(state.reason ?? "?"))")
                    self.finish(CallEndReason.from(server: state.reason))
                    return
                }
            }
        }
    }

    /// Соединение с сервером сигналинга изменилось: обрыв — «связь восстанавливается», отказ — конец.
    func linkChanged(_ link: CallSignalClient.Link) {
        // Реплики чата с гостем «в пути» при обрыве не дойдут (2.0-B): «не отправлено».
        if link != .open { guestChat.connectionLost() }
        switch link {
        case .reconnecting where phase == .active:
            phase = .reconnecting
            watchWhileReconnecting()
        case .open where phase == .reconnecting:
            phase = .active
            video?.relayRestored()
        case .refused(let code) where phase.isLive:
            finish(code == 4004 ? .error : .lostConnection)
        default: break
        }
    }
}
