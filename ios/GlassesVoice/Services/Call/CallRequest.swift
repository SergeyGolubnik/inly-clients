//
//  CallRequest.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: заявка на исходящий звонок — кому (контакт, ссылка) и имя для страницы собеседника;
//  `client_id` делает повтор запроса тем же звонком.
//  Зачем: тело `POST /v1/calls` (backend/API.md «Звонки»); экран набора (фаза 4) собирает её из полей листа.
//  Связи: BackendSessionClient+Calls, CallEngine.
//

import Foundation

/// Заявка на исходящий звонок.
struct CallRequest: Equatable {
    /// Кому звоним.
    enum Target: Equatable {
        /// Контакт Совы (id своей строки контакта на сервере).
        case contact(id: String)
        /// По ссылке; `code` — перезвонить по той же ссылке.
        case link(code: String?)
    }

    /// Ключ идемпотентности (UUID): повтор запроса — тот же звонок.
    var clientID = UUID().uuidString.lowercased()
    /// Кому звоним.
    var target: Target
    /// Имя звонящего для страницы собеседника (`StorageKeys.displayName`).
    var label: String?
    /// Показывать имя звонящего в превью ссылки в мессенджере (`preview_name`, по умолчанию да).
    var previewName = true
    /// Видеозвонок: камера включена с начала (`kind: video`, план 2026-10-17-video-calls).
    var video = false

    /// Тело `POST /v1/calls`.
    var body: [String: Any] {
        // Куда звоним.
        let to: [String: Any]
        switch target {
        case .contact(let id): to = ["contact_id": id]
        case .link(let code): to = code.map { ["link": true, "code": $0] } ?? ["link": true]
        }
        // Тело запроса.
        var body: [String: Any] = ["client_id": clientID, "to": to, "kind": video ? "video" : "audio"]
        if let label { body["label"] = label }
        if case .link = target { body["preview_name"] = previewName }
        return body
    }
}
