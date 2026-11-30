//
//  CallServerState.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: состояние звонка из сообщений реле `hello` и `state` — состояние сервера, причина конца, время ответа,
//  предел и цена звонка.
//  Зачем: CallEngine отражает переходы сервера (§4.2) без разбора словарей.
//  Связи: CallSignal, CallEngine; тесты CallSignalTests.
//

import Foundation

/// Состояние звонка из `hello`/`state`.
struct CallServerState: Equatable {
    /// Видео звонка из `hello` после переподключения.
    struct Video: Equatable {
        /// Транспорт видео: `webrtc` | `relay`.
        let transport: String
        /// Камера собеседника включена.
        let peerOn: Bool
    }

    /// Состояние сервера: created | ringing | active | ended | failed.
    let state: String
    /// Причина конца (ended/failed).
    let reason: String?
    /// Когда ответили (unix-секунды) или nil.
    let answeredAt: Int?
    /// Предел длительности (с).
    let maxSeconds: Int
    /// Сколько токенов стоил звонок (в конце).
    let chargedCents: Int
    /// Контакт собеседника у меня (`GET /v1/calls/:id`, фаза 5) или nil.
    var contactID: String? = nil
    /// Видео после переподключения (`hello.video`): транспорт и камера собеседника; nil — сервер не прислал.
    var video: Video? = nil
    /// Звонок с камерой с начала (`kind: video`).
    var isVideo = false

    /// Разбор полей состояния.
    init(json object: [String: Any]) {
        state = object["state"] as? String ?? ""
        reason = object["reason"] as? String ?? object["end_reason"] as? String
        answeredAt = (object["answered_at"] as? NSNumber)?.intValue
        maxSeconds = (object["max_seconds"] as? NSNumber)?.intValue ?? 0
        chargedCents = (object["charged_cents"] as? NSNumber)?.intValue ?? 0
        contactID = object["contact_id"] as? String
        if let video = object["video"] as? [String: Any] {
            self.video = Video(transport: video["transport"] as? String ?? VideoTransport.webrtc.rawValue, peerOn: video["peer_on"] as? Bool ?? false)
        }
        isVideo = object["kind"] as? String == "video"
    }

    /// Готовое состояние (тесты).
    init(state: String, reason: String? = nil, answeredAt: Int? = nil, maxSeconds: Int = 0, chargedCents: Int = 0) {
        self.state = state
        self.reason = reason
        self.answeredAt = answeredAt
        self.maxSeconds = maxSeconds
        self.chargedCents = chargedCents
    }
}
