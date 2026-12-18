//
//  ContactChatViewModel+GroupCall.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: звонок в чате группы (C-0071): можно ли звонить (`canGroupCall` — группа, я в ней, звонки в сборке),
//  идущий звонок для плашки «Идёт звонок · N · Войти» (`groupCallBanner` — есть, пока я не в этом звонке), начало
//  звонка из шапки (`groupCall(video:)`) и вход по плашке (`joinGroupCall()`).
//  Зачем: звонок группы начинается без звонка телефону — о нём узнают из чата; системный звонок CallKit и комнату
//  открывает `GroupCallRinger`, модель только зовёт его (как Android ChatViewModel, H-0096 п. 1).
//  Связи: ContactChatViewModel (groupID, groupEntry, groupCalls), GroupCallRinger (start/join, manager.active),
//  ChatGroupCallBanner, ContactChatScreen; GroupChatViewModelTests.
//

import Foundation

/// Идущий звонок группы для плашки в чате: id, сколько человек в комнате и видео ли это.
struct GroupCallBanner: Equatable {
    /// id звонка (= комната LiveKit).
    let callID: String
    /// Сколько человек уже в комнате.
    let count: Int
    /// Видеозвонок (`kind: video`).
    let video: Bool
}

/// Звонок в чате группы.
extension ContactChatViewModel {
    /// Можно звонить в группе: это чат группы, я всё ещё её участник и звонки группы есть в сборке.
    var canGroupCall: Bool { groupID != nil && groupEntry != nil && groupCalls != nil }

    /// Комната остаётся активной и после тайм-аута CallKit, и когда я уже вошёл (плашка скрыта).
    var activeGroupCall: GroupCallInfo? {
        // После удаления группы или исключения кадр конца может уже не прийти (ERR-0160).
        guard canGroupCall, let groupID else { return nil }
        return groupCalls?.manager.active[groupID.lowercased()]
    }

    /// Идущий звонок группы, в котором меня нет; nil — звонка нет, я в нём или это личный чат.
    /// Плашка живёт по `manager.active` (кадры `group_call` и `GET …/calls/active` при открытии чата).
    var groupCallBanner: GroupCallBanner? {
        guard let call = activeGroupCall else { return nil }
        // Я уже в этом звонке — входить некуда, плашки нет.
        let manager = groupCalls?.manager
        if manager?.busy == true, manager?.call?.id == call.id { return nil }
        return GroupCallBanner(callID: call.id, count: call.participants.count, video: call.video)
    }

    /// Начать звонок в группе (кнопка шапки): системный звонок и комната — в ринге, экран звонка появится сам.
    func groupCall(video: Bool) {
        guard canGroupCall, let groupID else { return }
        Task { await groupCalls?.start(groupID: groupID, video: video) }
    }

    /// Войти в идущий звонок по плашке «Войти»: системный звонок и комната — в ринге.
    func joinGroupCall() {
        guard let groupID, let banner = groupCallBanner else { return }
        Task {
            guard groupCallBanner?.callID == banner.callID else { return }
            _ = await groupCalls?.join(callID: banner.callID, groupID: groupID, video: banner.video)
        }
    }
}
