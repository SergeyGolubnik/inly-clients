//
//  CallTicket.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: ответ сервера на создание звонка или ответ на него — id, состояние, адрес реле, ссылка, предел
//  длительности.
//  Зачем: по `ws_url` CallEngine подключается к реле, по `url` экран показывает QR и делится ссылкой (фаза 4).
//  Связи: BackendSessionClient+Calls, CallEngine.
//

import Foundation

/// Звонок на сервере.
struct CallTicket: Equatable {
    /// Id звонка (UUID).
    let callID: String
    /// Состояние сервера: created | ringing | active | ended | failed.
    let state: String
    /// Адрес сокета реле.
    let relayURL: URL
    /// Ссылка-звонок (только по ссылке).
    let link: URL?
    /// Код ссылки (только по ссылке).
    let code: String?
    /// Предел длительности (с).
    let maxSeconds: Int

    /// Разбор ответа сервера; nil — ответ без id или адреса реле.
    init?(json object: [String: Any]) {
        guard let id = object["call_id"] as? String, let ws = (object["ws_url"] as? String).flatMap(URL.init(string:)) else { return nil }
        callID = id
        state = object["state"] as? String ?? "created"
        relayURL = ws
        link = (object["url"] as? String).flatMap(URL.init(string:))
        code = object["code"] as? String
        maxSeconds = (object["max_seconds"] as? NSNumber)?.intValue ?? 0
    }

    /// Готовый билет (тесты, превью).
    init(callID: String, state: String, relayURL: URL, link: URL? = nil, code: String? = nil, maxSeconds: Int) {
        self.callID = callID
        self.state = state
        self.relayURL = relayURL
        self.link = link
        self.code = code
        self.maxSeconds = maxSeconds
    }
}
