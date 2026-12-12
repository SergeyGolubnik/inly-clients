//
//  GroupCallModels.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: звонок группы (C-0071, ADR-078) — модель `GroupCall` и её разбор из JSON сервера
//  (protocol/group-calls.md, фикстуры `group_calls.*`).
//  Зачем: экраны, пуши и менеджер говорят на одних типах; поля и смысл — как GroupCallModels.kt на Android.
//  Связи: GroupCallsBackend (разбор ответов), GroupCallManager, GroupCallKeyRing, DeviceChannelEvent (кадр `group_call`).
//

import Foundation

/// Звонок группы (`GroupCall`).
struct GroupCallInfo: Equatable, Sendable {
    /// Предел участников по умолчанию (`GROUP_CALL_MAX`).
    static let max = 6

    /// id звонка (= комната LiveKit), нижний регистр.
    let id: String
    /// Группа, нижний регистр.
    let groupID: String
    /// Видеозвонок (`kind: video`).
    let video: Bool
    /// Кто начал (member_id).
    let startedBy: String
    /// Когда начат.
    let startedAt: Date
    /// Закончился (`ended_at` не null).
    let ended: Bool
    /// Кто сейчас в комнате (member_id).
    let participants: [String]
    /// Предел участников.
    var maxParticipants = GroupCallInfo.max

    /// Разбор `GroupCall`; nil — нет id или группы.
    init?(json object: [String: Any]) {
        guard let id = (object["id"] as? String)?.lowercased(), let group = (object["group_id"] as? String)?.lowercased() else { return nil }
        self.id = id
        groupID = group
        video = object["kind"] as? String == "video"
        startedBy = (object["started_by"] as? String)?.lowercased() ?? ""
        startedAt = Date(timeIntervalSince1970: (object["started_at"] as? NSNumber)?.doubleValue ?? 0)
        ended = (object["ended_at"] as? NSNumber) != nil
        participants = (object["participants"] as? [String] ?? []).map { $0.lowercased() }
        maxParticipants = (object["max_participants"] as? NSNumber)?.intValue ?? Self.max
    }

    /// Звонок из готовых значений (тесты).
    init(id: String, groupID: String, video: Bool = false, startedBy: String = "", startedAt: Date = Date(timeIntervalSince1970: 0),
         ended: Bool = false, participants: [String] = []) {
        self.id = id
        self.groupID = groupID
        self.video = video
        self.startedBy = startedBy
        self.startedAt = startedAt
        self.ended = ended
        self.participants = participants
    }
}
