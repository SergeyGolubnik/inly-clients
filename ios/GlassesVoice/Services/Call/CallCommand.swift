//
//  CallCommand.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: намерение приложения в сокет реле (backend/API.md «Реле»): ответить, отклонить, положить, удержание,
//  микрофон, чат, видео.
//  Зачем: одна сериализация для CallEngine и тестов (снимок JSON сигналинга, план §11).
//  Связи: CallSignalClient, CallEngine; тесты CallSignalTests.
//

import Foundation

/// Намерение в сокет реле.
enum CallCommand: Equatable {
    /// Ответить (вызываемый).
    case answer
    /// Отклонить до ответа.
    case decline
    /// Положить трубку.
    case hangup
    /// Удержание (входящий сотовый) / снятие.
    case hold(Bool)
    /// Микрофон выключен / включён.
    case mute(Bool)
    /// Реплика чата гостю по ссылке (2.0-B, вопрос 11a).
    case chat(clientID: String, text: String)
    /// Моя камера вкл/выкл; звонящий — ещё и транспорт видео (план 2026-10-17-video-calls).
    case video(on: Bool, transport: String?)
    /// Предложение SDP (только звонящий).
    case sdpOffer(String)
    /// Ответ SDP (только собеседник).
    case sdpAnswer(String)
    /// Свой кандидат ICE.
    case ice(candidate: String, mid: String?, index: Int)
    /// Попросить у собеседника ключевой кадр (видео через реле).
    case keyframe
    /// Путь видео для статистики сервера (p2p / turn… / relay).
    case videoPath(String)

    /// JSON-объект команды.
    var json: [String: Any] {
        switch self {
        case .answer: return ["type": "answer"]
        case .decline: return ["type": "decline"]
        case .hangup: return ["type": "hangup"]
        case .hold(let on): return ["type": on ? "hold" : "resume"]
        case .mute(let on): return ["type": "mute", "on": on]
        case .chat(let clientID, let text): return ["type": "message", "client_id": clientID, "text": text]
        case .video(let on, let transport):
            // Поля сигнала камеры.
            var object: [String: Any] = ["type": "video", "on": on]
            if let transport { object["transport"] = transport }
            return object
        case .sdpOffer(let sdp): return ["type": "sdp_offer", "sdp": sdp]
        case .sdpAnswer(let sdp): return ["type": "sdp_answer", "sdp": sdp]
        case .ice(let candidate, let mid, let index):
            // Поля кандидата.
            var object: [String: Any] = ["type": "ice", "candidate": candidate, "index": index]
            if let mid { object["mid"] = mid }
            return object
        case .keyframe: return ["type": "keyframe"]
        case .videoPath(let path): return ["type": "video_path", "path": path]
        }
    }

    /// Строка JSON для текстового кадра (ключи по алфавиту — стабильный снимок в тестах).
    var text: String {
        guard let data = try? JSONSerialization.data(withJSONObject: json, options: [.sortedKeys]),
              let string = String(data: data, encoding: .utf8) else { return "{}" }
        return string
    }
}
