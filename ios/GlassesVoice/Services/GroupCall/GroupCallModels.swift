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
    /// Полные identity в том же порядке, что и участники.
    let identities: [String]
    /// Предел участников.
    var maxParticipants = GroupCallInfo.max

    /// Разбор `GroupCall`. Неполный или неоднозначный состав не подтверждает передачу.
    init?(json object: [String: Any]) {
        guard let id = (object["id"] as? String)?.lowercased(), let group = (object["group_id"] as? String)?.lowercased() else { return nil }
        self.id = id
        groupID = group
        video = object["kind"] as? String == "video"
        startedBy = (object["started_by"] as? String)?.lowercased() ?? ""
        startedAt = Date(timeIntervalSince1970: (object["started_at"] as? NSNumber)?.doubleValue ?? 0)
        ended = (object["ended_at"] as? NSNumber) != nil
        guard let members = object["participants"] as? [String], let entries = object["identities"] as? [String] else { return nil }
        participants = members.map { $0.lowercased() }
        identities = entries.map { $0.lowercased() }
        guard participants.count <= Self.max, Set(participants).count == participants.count,
              identities.map(groupCallMember) == participants else { return nil }
        for (member, entry) in zip(participants, identities) {
            guard !member.isEmpty, let number = Int(entry.dropFirst(member.count + 1)), number > 0,
                  entry == "\(member):\(number)" else { return nil }
        }
        maxParticipants = (object["max_participants"] as? NSNumber)?.intValue ?? Self.max
    }

    /// Звонок из готовых значений (тесты).
    init(id: String, groupID: String, video: Bool = false, startedBy: String = "", startedAt: Date = Date(timeIntervalSince1970: 0),
         ended: Bool = false, participants: [String] = [], identities: [String] = []) {
        self.id = id
        self.groupID = groupID
        self.video = video
        self.startedBy = startedBy
        self.startedAt = startedAt
        self.ended = ended
        self.participants = participants
        self.identities = identities
    }
}
