//
//  GroupCallIncomingPush.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: разбор VoIP-пуша группового звонка (push.md § «Групповой звонок»):
//  `inly: {kind: "group_call", call_id, group_id, video, started_by}`.
//  Зачем: VoIP-пуш группы не должен попасть в движок 1:1 (тот показал бы «Inly» и тут же закончил звонок).
//  Связи: VoIPPushService (`onGroupIncoming`), GroupCallRinger.
//

import Foundation

/// Входящий групповой звонок из VoIP-пуша.
struct GroupCallIncomingPush: Equatable {
    /// Звонок (UUID в нижнем регистре).
    let callID: String
    /// Группа.
    let groupID: String
    /// Видеозвонок.
    var video = false
    /// Кто начал (member_id).
    var startedBy: String?

    /// Разбор тела; nil — не групповой звонок или кривые id.
    static func parse(_ payload: [AnyHashable: Any]) -> GroupCallIncomingPush? {
        guard let fields = payload["inly"] as? [String: Any], fields["kind"] as? String == "group_call",
              let call = fields["call_id"] as? String, UUID(uuidString: call) != nil,
              let group = fields["group_id"] as? String, UUID(uuidString: group) != nil else { return nil }
        return GroupCallIncomingPush(callID: call.lowercased(), groupID: group.lowercased(), video: fields["video"] as? Bool ?? false,
                                     startedBy: (fields["started_by"] as? String)?.lowercased())
    }

    /// UUID звонка для CallKit (тот же, что на сервере).
    var uuid: UUID { UUID(uuidString: callID) ?? UUID() }
}
