//
//  CallSignal.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: JSON-сообщение сервера сигналинга (backend/API.md «Реле»): hello/state, присоединение и обрыв собеседника,
//  удержание, звук выкл., субтитры, предупреждения о пределе и резерве, ошибка;
//  видео (план 2026-10-17-video-calls): камера собеседника и транспорт, SDP, кандидаты ICE, запрос ключевого кадра.
//  Зачем: CallEngine реагирует на типизированные события, а не на словари; неизвестный тип пропускается (новые поля
//  сервера старым сборкам не мешают, A11).
//  Связи: CallSignalClient (разбор), CallEngine; тесты CallSignalTests.
//

import Foundation

/// Сообщение реле от сервера.
enum CallSignal: Equatable {
    /// Подключение к реле принято: моя нога и состояние звонка.
    case hello(leg: String, state: CallServerState)
    /// Состояние звонка изменилось.
    case state(CallServerState)
    /// Собеседник подключился (или вернулся после обрыва, `restored`).
    case peerJoined(restored: Bool)
    /// Связь собеседника оборвалась — ждём его переподключения.
    case peerDegraded
    /// Собеседник поставил звонок на удержание / снял.
    case peerHold(Bool)
    /// Собеседник выключил / включил микрофон.
    case peerMute(Bool)
    /// Субтитр от собеседника: `dir` out — его речь, in — моя речь.
    case subtitle(from: String, dir: String, text: String, final: Bool)
    /// Предупреждение: `kind` — reserve_warning | free_limit_warning | max_duration_warning, секунд до конца.
    case warning(kind: String, secondsLeft: Int)
    /// Ошибка сервера в сокете (`code`).
    case error(code: String)
    /// Чат с гостем (2.0-B, вопрос 11a): реплика собеседника — id, текст, время (unix-секунды).
    case chatMessage(id: String, text: String, at: Int?)
    /// Моя реплика передана: `client_id` и id на сервере.
    case chatSent(clientID: String, id: String)
    /// Моя реплика не отправлена: `client_id` и код (`peer_offline`, `chat_unavailable`, `message_rejected`…).
    case chatFailed(clientID: String, code: String)
    /// Камера собеседника вкл/выкл и транспорт видео (теперь всегда `webrtc`, C-0029).
    case video(on: Bool, transport: String)
    /// Предложение SDP звонящего.
    case sdpOffer(String)
    /// Ответ SDP собеседника.
    case sdpAnswer(String)
    /// Кандидат ICE собеседника (пустой — конец кандидатов).
    case ice(candidate: String, mid: String?, index: Int)
    /// Собеседник просит ключевой кадр (видео через реле).
    case keyframe

    /// Сигнал видео (его разбирает видеосессия звонка).
    var isVideo: Bool {
        switch self {
        case .video, .sdpOffer, .sdpAnswer, .ice, .keyframe: return true
        default: return false
        }
    }

    /// Разбор JSON; nil — неизвестный или служебный тип (pong).
    static func parse(_ object: [String: Any]) -> CallSignal? {
        switch object["type"] as? String {
        case "hello": return .hello(leg: object["leg"] as? String ?? "", state: CallServerState(json: object))
        case "state": return .state(CallServerState(json: object))
        case "peer_joined": return .peerJoined(restored: false)
        case "peer_restored": return .peerJoined(restored: true)
        case "peer_degraded": return .peerDegraded
        case "peer_hold": return .peerHold(true)
        case "peer_resume": return .peerHold(false)
        case "peer_mute": return .peerMute(object["on"] as? Bool ?? false)
        case "subtitle":
            return .subtitle(from: object["from"] as? String ?? "", dir: object["dir"] as? String ?? "out", text: object["text"] as? String ?? "",
                             final: object["final"] as? Bool ?? false)
        case "reserve_warning", "free_limit_warning", "max_duration_warning":
            return .warning(kind: object["type"] as? String ?? "", secondsLeft: (object["seconds_left"] as? NSNumber)?.intValue ?? 0)
        case "error": return .error(code: object["code"] as? String ?? "")
        case "message":
            guard let id = object["id"] as? String, let text = object["text"] as? String else { return nil }
            return .chatMessage(id: id, text: text, at: (object["at"] as? NSNumber)?.intValue)
        case "message_sent":
            guard let clientID = object["client_id"] as? String, let id = object["id"] as? String else { return nil }
            return .chatSent(clientID: clientID, id: id)
        case "message_failed":
            guard let clientID = object["client_id"] as? String else { return nil }
            return .chatFailed(clientID: clientID, code: object["code"] as? String ?? "")
        case "video": return .video(on: object["on"] as? Bool ?? false, transport: object["transport"] as? String ?? VideoTransport.webrtc.rawValue)
        case "sdp_offer": return (object["sdp"] as? String).map(CallSignal.sdpOffer)
        case "sdp_answer": return (object["sdp"] as? String).map(CallSignal.sdpAnswer)
        case "ice":
            guard let candidate = object["candidate"] as? String else { return nil }
            return .ice(candidate: candidate, mid: object["mid"] as? String, index: (object["index"] as? NSNumber)?.intValue ?? 0)
        case "keyframe": return .keyframe
        default: return nil
        }
    }
}
