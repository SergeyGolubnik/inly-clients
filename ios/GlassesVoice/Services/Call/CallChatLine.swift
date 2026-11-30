//
//  CallChatLine.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: одна реплика чата с гостем по ссылке во время звонка: моя или гостя, текст, время, состояние своей
//  (отправляется / отправлена / не отправлена с кодом).
//  Зачем: 2.0-B, Ф9 (вопрос 11a, «да» владельца 12.10): чат на странице `/c/<код>`, пока она открыта, — кадр `message`
//  реле без хранения на сервере; на телефоне реплики живут только до конца звонка.
//  Связи: CallGuestChat, CallSignal (`chat*`), CallChatViewModel.
//

import Foundation

/// Реплика чата с гостем.
struct CallChatLine: Identifiable, Equatable {
    /// Состояние своей реплики.
    enum State: Equatable {
        /// Отправляется.
        case sending
        /// Сервер передал гостю.
        case sent
        /// Не отправлена (код отказа реле).
        case failed(String)
    }

    /// Id (своя до ответа — `client_id`).
    var id: String
    /// Ключ своей реплики.
    let clientID: String?
    /// Моя реплика.
    let mine: Bool
    /// Текст.
    let text: String
    /// Когда.
    let at: Date
    /// Состояние своей.
    var state: State = .sent
}
