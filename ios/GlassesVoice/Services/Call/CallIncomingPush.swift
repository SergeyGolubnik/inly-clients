//
//  CallIncomingPush.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: разбирает тело VoIP-пуша входящего звонка (`inly: {kind: call, call_id, contact_id}`
//  — backend/lib/call-push.mjs) и касание обычного пуша звонка (`inly: {kind: call, call_id}`).
//  Зачем: план «Общение», фаза 5 — пуш без имён и текста: имя приложение берёт из своей метки контакта.
//  Связи: VoIPPushService, PushTap, CallEngine (+Incoming), CallIncomingPushTests.
//

import Foundation

/// Входящий звонок из пуша.
struct CallIncomingPush: Equatable {
    /// Звонок на сервере (UUID в нижнем регистре).
    let callID: String
    /// Строка контакта у меня (имя — из локальной метки); nil — неизвестно.
    let contactID: String?
    /// Видеозвонок: камера звонящего включена с начала (`sova.video`, план 2026-10-17-video-calls).
    var video = false

    /// Разбор тела пуша; nil — не звонок или нет корректного `call_id`.
    static func parse(_ payload: [AnyHashable: Any]) -> CallIncomingPush? {
        guard let fields = payload["inly"] as? [String: Any], fields["kind"] as? String == "call",
              let raw = fields["call_id"] as? String, UUID(uuidString: raw) != nil else { return nil }
        return CallIncomingPush(callID: raw.lowercased(), contactID: fields["contact_id"] as? String,
                                video: fields["video"] as? Bool ?? false)
    }

    /// UUID звонка для системы (тот же, что на сервере).
    var uuid: UUID { UUID(uuidString: callID) ?? UUID() }
}
