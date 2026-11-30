//
//  CallGuestChat.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: чат с гостем по ссылке во время звонка: реплики, непрочитанные, «чат недоступен» (собеседник — не
//  гость браузера, сервер ответил `chat_unavailable`); готовит команду `message` реле и разбирает ответы `message`,
//  `message_sent`, `message_failed`.
//  Зачем: 2.0-B, Ф9 (вопрос 11a): окно чата на странице `/c/<код>` — собеседник без приложения может написать, а
//  звонящий — ответить (`charged_cents` — только в его кадрах).
//  Связи: CallChatLine, CallCommand (`chat`), CallSignal (`chat*`), CallEngine (`guestChat`, отправка),
//  CallChatViewModel; CallGuestChatTests.
//

import Foundation
import Observation

/// Чат с гостем в звонке.
@MainActor
@Observable
final class CallGuestChat {
    /// Реплики по времени.
    private(set) var lines: [CallChatLine] = []
    /// Непрочитанные реплики гостя (лист чата закрыт).
    private(set) var unread = 0
    /// Сервер сказал, что чат в этом звонке недоступен (собеседник — приложение, не браузер).
    private(set) var isUnavailable = false
    /// Лист чата открыт (реплики гостя сразу прочитаны).
    var isOpen = false {
        didSet { if isOpen { unread = 0 } }
    }

    /// Часы.
    @ObservationIgnored private let now: () -> Date

    /// Чат с часами `now`.
    init(now: @escaping () -> Date = Date.init) {
        self.now = now
    }

    /// Новый звонок: пусто.
    func reset() {
        lines = []
        unread = 0
        isUnavailable = false
        isOpen = false
    }

    /// Своя реплика: добавляет «отправляется» и возвращает команду реле; пустой текст — nil.
    func prepare(_ text: String) -> CallCommand? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !isUnavailable else { return nil }
        // Ключ реплики (он же id до ответа).
        let clientID = UUID().uuidString.lowercased()
        lines.append(CallChatLine(id: clientID, clientID: clientID, mine: true, text: trimmed, at: now(), state: .sending))
        return .chat(clientID: clientID, text: trimmed)
    }

    /// Ответ реле на реплику или реплика гостя.
    func receive(_ signal: CallSignal) {
        switch signal {
        case .chatMessage(let id, let text, let at):
            guard !lines.contains(where: { $0.id == id }) else { return }
            lines.append(CallChatLine(id: id, clientID: nil, mine: false, text: text,
                                      at: at.map { Date(timeIntervalSince1970: TimeInterval($0)) } ?? now()))
            if !isOpen { unread += 1 }
        case .chatSent(let clientID, let id):
            update(clientID) {
                $0.id = id
                $0.state = .sent
            }
        case .chatFailed(let clientID, let code):
            if code == "chat_unavailable" { isUnavailable = true }
            update(clientID) { $0.state = .failed(code) }
        default:
            break
        }
    }

    /// Звонок оборвался: «отправляется» → «не отправлено».
    func connectionLost() {
        for index in lines.indices where lines[index].state == .sending { lines[index].state = .failed("peer_offline") }
    }

    /// Меняет свою реплику по `client_id`.
    private func update(_ clientID: String, _ change: (inout CallChatLine) -> Void) {
        guard let index = lines.firstIndex(where: { $0.clientID == clientID }) else { return }
        change(&lines[index])
    }
}
