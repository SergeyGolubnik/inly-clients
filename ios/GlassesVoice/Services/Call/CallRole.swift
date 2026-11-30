//
//  CallRole.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: роль этого iPhone в звонке — звонящий, вызываемый контакт или ответивший по ссылке.
//  Зачем: звонящий ведёт разговор, вызываемый — «проход» (микрофон → реле → динамик), как на странице собеседника.
//  Связи: CallEngine, CallEngine+Incoming.
//

import Foundation

/// Роль iPhone в звонке.
enum CallRole: Equatable {
    /// Звонящий: платит за звонок.
    case caller
    /// Вызываемый контакт (VoIP-пуш или обычный пуш): проход.
    case callee
    /// Ответ по ссылке-звонку, открытой на этом iPhone (`callee-by-link`): проход.
    case calleeByLink

    /// Сторона звонящего (только она платит за звонок).
    var isCaller: Bool { self == .caller }
}
