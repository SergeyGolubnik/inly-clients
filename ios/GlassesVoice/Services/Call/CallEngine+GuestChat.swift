//
//  CallEngine+GuestChat.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: чат с гостем по ссылке во время звонка — доступен ли (я звоню по ссылке, разговор идёт, сервер не
//  ответил «недоступно»), отправка реплики кадром `message` реле.
//  Зачем: 2.0-B, Ф9 (вопрос 11a): окно чата на странице `/c/<код>` с ответом из приложения; без хранения на сервере.
//  Связи: CallEngine (`guestChat`, `relay`), CallGuestChat, CallCommand (`chat`), CallChatViewModel.
//

import Foundation

/// Чат с гостем.
extension CallEngine {
    /// Чат с гостем возможен: я звоню по ссылке и разговор идёт.
    var canChatWithGuest: Bool {
        guard role == .caller, case .link = lastRequest?.target, !guestChat.isUnavailable else { return false }
        return phase == .active || phase == .reconnecting
    }

    /// Отправляет реплику гостю; нет связи с сервером — реплика сразу «не отправлено».
    func sendGuestMessage(_ text: String) {
        guard canChatWithGuest, let command = guestChat.prepare(text), case .chat(let clientID, _) = command else { return }
        guard let signal, signal.link == .open else {
            guestChat.receive(.chatFailed(clientID: clientID, code: "peer_offline"))
            return
        }
        signal.send(command)
        log.note(.talk, "звонок: реплика чата гостю (\(text.count) знаков)")
    }
}
