//
//  ChatTimelineItem.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: одно событие ленты контакта для `InlyEventBubble`: звонок (исходящий справа, входящий слева), время и
//  длительность или «Не ответили»; с 2.0-B сюда же встанут сообщения и файлы.
//  Зачем: лента «как в WhatsApp» (владелец 12.10) получает готовые строки, форматирование — не во вью (ADR-0009).
//  Связи: RecentCall, RecentCallRowModel (длительность), ContactChatViewModel, ContactChatScreen.
//

import Foundation

/// Событие ленты контакта.
struct ChatTimelineItem: Identifiable, Equatable {
    /// Id события (id звонка).
    let id: String
    /// Символ.
    let symbol: String
    /// Заголовок.
    let title: String
    /// Подпись: время · длительность.
    let detail: String
    /// Своё событие (справа).
    let isMine: Bool
    /// Когда (для порядка).
    let date: Date?
    /// Хвостик пузыря: первое событие подряд с этой стороны (ChatTimelineBuilder, 16.10).
    var showsTail = true

    /// Событие из недавнего звонка; `isGroup` — звонок в группе: заголовок «Звонок в группе» (был в звонке) или
    /// «Пропущенный звонок в группе» (звонили, не вошёл), C-0071.
    init(call: RecentCall, isGroup: Bool = false) {
        id = call.id
        isMine = call.outgoing
        symbol = call.outgoing ? InlySymbol.callOutgoing : InlySymbol.callIncoming
        if isGroup {
            // В группе направление «исходящий/входящий» ничего не говорит: важно, был я в звонке или пропустил его.
            title = call.answeredAt != nil ? L10n.GroupCall.chatCall : L10n.GroupCall.chatMissed
        } else {
            title = call.outgoing ? L10n.Communication.chatCallOutgoing : L10n.Communication.chatCallIncoming
        }
        date = call.createdAt ?? call.endedAt
        // Когда и сколько.
        let when = date.map { $0.shortStamp() } ?? ""
        let length = call.durationSeconds.map(RecentCallRowModel.duration) ?? L10n.Communication.recentNotAnswered
        detail = L10n.Communication.recentDetail(when, length)
    }
}
