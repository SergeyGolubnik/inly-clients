//
//  GroupCallJoin.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: билет входа в комнату LiveKit (`GroupCallJoin`, protocol/group-calls.md): звонок, адрес, токен,
//  моя identity и наш TURN; разбор ответа сервера.
//  Зачем: экраны, пуши и менеджер говорят на одних типах; поля и смысл — как GroupCallModels.kt на Android.
//  Связи: GroupCallsBackend (разбор ответов), GroupCallManager (вход), GroupCallInfo.
//

import Foundation

/// Билет входа (`GroupCallJoin`): звонок, адрес LiveKit, токен комнаты, моя identity и наш TURN.
struct GroupCallJoin: Equatable, Sendable {
    /// Звонок.
    let call: GroupCallInfo
    /// Адрес LiveKit `wss://inly.chat/lk`.
    let url: String
    /// JWT комнаты на 1 ч.
    let token: String
    /// Моя identity LiveKit `<member_id>:<порядковый номер телефона в комнате>`.
    let identity: String
    /// ICE-серверы звонка (coturn с кредами).
    let iceServers: [VideoIceConfig.Server]

    /// Разбор ответа; nil — нет звонка, адреса, токена или identity.
    init?(json object: [String: Any]) {
        guard let callObject = object["call"] as? [String: Any], let call = GroupCallInfo(json: callObject),
              let url = object["lk_url"] as? String, let token = object["token"] as? String,
              let identity = (object["identity"] as? String)?.lowercased(), call.identities.contains(identity) else { return nil }
        self.call = call
        self.url = url
        self.token = token
        self.identity = identity
        iceServers = VideoIceConfig(json: object).servers
    }

    /// Билет из готовых значений (тесты).
    init(call: GroupCallInfo, url: String = "wss://example/lk", token: String = "t", identity: String, iceServers: [VideoIceConfig.Server] = []) {
        self.call = call
        self.url = url
        self.token = token
        self.identity = identity
        self.iceServers = iceServers
    }
}
