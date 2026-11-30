//
//  RecentCall.swift
//  Inly · Сервисы / Общение
//
//  Что делает: запись журнала звонков на этом iPhone (ADR-051): направление, по ссылке или контакту, когда
//  и чем закончился — без содержимого разговора.
//  Зачем: список «Общения» показывает недавние звонки и «Перезвонить» (план §5 сценарий 7); сервер историю
//  звонков не хранит (ADR-014, ADR-051).
//  Связи: CallEngine (пишет по концу звонка), ContactsStore (хранит), CommunicationService, CommunicationViewModel.
//

import Foundation

/// Недавний звонок.
struct RecentCall: Identifiable, Equatable, Codable {
    /// Идентификатор звонка.
    let id: String
    /// Исходящий (я звонил).
    let outgoing: Bool
    /// По ссылке (`true`) или контакту.
    let viaLink: Bool
    /// Контакт, если звонок контакту.
    let contactID: String?
    /// Когда создан.
    let createdAt: Date?
    /// Когда ответили; `nil` — не дозвонились.
    let answeredAt: Date?
    /// Когда закончился.
    let endedAt: Date?
    /// Причина конца.
    let endReason: CallEndReason?

    /// Строка из готовых значений (превью, тесты).
    init(id: String, outgoing: Bool, viaLink: Bool, contactID: String? = nil, createdAt: Date? = nil,
         answeredAt: Date? = nil, endedAt: Date? = nil, endReason: CallEndReason? = nil) {
        self.id = id
        self.outgoing = outgoing
        self.viaLink = viaLink
        self.contactID = contactID
        self.createdAt = createdAt
        self.answeredAt = answeredAt
        self.endedAt = endedAt
        self.endReason = endReason
    }

    /// Длительность разговора от ответа до конца (секунды); не дозвонились — `nil`.
    var durationSeconds: Int? {
        guard let answeredAt, let endedAt else { return nil }
        return max(0, Int(endedAt.timeIntervalSince(answeredAt)))
    }
}
