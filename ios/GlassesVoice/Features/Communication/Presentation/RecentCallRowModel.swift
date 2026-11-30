//
//  RecentCallRowModel.swift
//  Inly · Общение · Отображение
//
//  Что делает: строка «Недавних»: кто (по ссылке или имя контакта), направление символом, «дата · длительность» или
//  «Не ответили»; без содержимого разговора.
//  Зачем: «Перезвонить» из списка (план §5 сценарий 7); форматирование дат и длительности — не во вью.
//  Связи: RecentCall, ContactsStore (метка), CommunicationViewModel, CommunicationRecentSection.
//

import Foundation

/// Строка недавнего звонка.
struct RecentCallRowModel: Identifiable, Equatable {
    /// Id звонка.
    let id: String
    /// Заголовок («Звонок по ссылке», «Звонок: Анна», «Входящий: Анна»).
    let title: String
    /// «11 окт., 14:32 · 3:05» или «… · Не ответили».
    let subtitle: String
    /// Символ направления.
    let symbol: String
    /// Контакт для «Перезвонить» (по ссылке — нет).
    let contactID: String?

    /// Строка по записи сервера и метке контакта.
    init(call: RecentCall, label: String?) {
        id = call.id
        contactID = call.contactID
        symbol = call.outgoing ? InlySymbol.callOutgoing : InlySymbol.callIncoming
        // Имя собеседника: метка или запасное.
        let name = label ?? L10n.Communication.contactUnnamed
        if call.viaLink && call.outgoing {
            title = L10n.Communication.recentOutgoingLink
        } else {
            title = call.outgoing ? L10n.Communication.recentOutgoing(name) : L10n.Communication.recentIncoming(name)
        }
        // Когда и сколько.
        let when = (call.createdAt ?? call.endedAt).map { $0.shortStamp() } ?? ""
        let length = call.durationSeconds.map(Self.duration) ?? L10n.Communication.recentNotAnswered
        subtitle = L10n.Communication.recentDetail(when, length)
    }

    /// Длительность «3:05» / «1:02:10».
    static func duration(_ seconds: Int) -> String {
        Duration.seconds(seconds).formatted(.time(pattern: seconds >= 3600 ? .hourMinuteSecond : .minuteSecond))
    }
}
