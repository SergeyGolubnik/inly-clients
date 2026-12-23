//
//  ChatTimelineBuilder.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: собирает ленту чата: сообщения и звонки по времени, разделитель перед каждым новым днём («Сегодня»,
//  «Вчера», «12 окт.»), «Новые сообщения» перед первым непрочитанным на момент открытия чата; хвостик пузыря — у первого
//  сообщения подряд с одной стороны (16.10); в группе — имя отправителя и упоминания «@Имя» (C-0052); сервисная строка
//  таймера исчезающих (C-0068) — как разделитель дня.
//  Зачем: 2.0-B, Ф9 — лента «как в WhatsApp» (владелец 12.10); чистая функция без состояния проверяется тестом.
//  Связи: ChatTimelineEntry, ChatMessageRow, ChatTimelineItem, ContactChatViewModel; ChatTimelineBuilderTests.
//

import Foundation

/// Сборка ленты чата.
enum ChatTimelineBuilder {
    /// Лента: `messages` и `calls` контакта, `peerName` — для цитат, `firstUnreadID` — первое непрочитанное при открытии;
    /// в группе — `isGroup`, права моей роли `canManage`, `senderTitle` (имя отправителя по сообщению) и `myMemberID`
    /// (упоминание меня в тексте), `members` — состав группы (nil — неизвестен или личный чат).
    static func entries(messages: [ChatMessage], calls: [RecentCall], peerName: String,
                        firstUnreadID: String?, now: Date = Date(), calendar: Calendar = .current,
                        isGroup: Bool = false, canManage: Bool = false,
                        senderTitle: ((ChatMessage) -> String?)? = nil, myMemberID: String? = nil,
                        members: Set<String>? = nil) -> [ChatTimelineEntry] {
        // Сообщения по id — для цитат; отложенные (C-0069) в ленте не стоят: они в плашке над полем ввода.
        let visible = messages.filter { !$0.isUnsent }
        let byID = Dictionary(visible.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        // SOS, по которым пришёл отбой (C-0117).
        let endedSos = SosMark.ended(visible)
        // События ленты с временем.
        var events: [(date: Date, entry: ChatTimelineEntry)] = visible.compactMap { message in
            // Строка таймера исчезающих (C-0068): не пузырь, а сервисная строка по центру; имя автора — группы по
            // `senderTitle`, личного чата — собеседника (`peerName`); у своего и без имени текста имени не нужно.
            if message.isService {
                guard let text = DisappearTimer.serviceText(message, name: senderTitle?(message) ?? peerName) else { return nil }
                return (message.createdAt, .service(id: message.id, text: text))
            }
            let replied = message.replyTo.flatMap { byID[$0] }
            // Опрос (C-0070): карточку `poll` строке собирает сам `ChatMessageRow` (как превью ссылки) — здесь
            // достаточно передать мой `member_id`: по нему видны итог, мой выбор и права закрыть.
            let left = !message.outgoing && isGroup && members.map { !$0.contains(message.senderMemberID?.lowercased() ?? "") } ?? false
            let row = ChatMessageRow(message: message, peerName: peerName, replied: replied, isGroup: isGroup,
                                     canManage: canManage, senderTitle: senderTitle, myMemberID: myMemberID, authorLeft: left, endedSos: endedSos)
            return (message.createdAt, .message(row))
        }
        // Идущий звонок группы (нет `endedAt`) в ленту не ставим: его показывает плашка «Идёт звонок · N», иначе
        // он выглядел бы «Пропущенным · Не ответили», пока ещё идёт (C-0076).
        for call in calls where !(isGroup && call.endedAt == nil) {
            // В группе звонок подписывается как групповой (C-0071), в личном — исходящий/входящий.
            let item = ChatTimelineItem(call: call, isGroup: isGroup)
            events.append((item.date ?? .distantPast, .call(item)))
        }
        events.sort { $0.date < $1.date }
        // Лента с разделителями.
        var result: [ChatTimelineEntry] = []
        var lastDay: Date?
        for event in events {
            let day = calendar.startOfDay(for: event.date)
            if day != lastDay {
                result.append(.day(id: String(Int(day.timeIntervalSince1970)), title: dayTitle(day, now: now, calendar: calendar)))
                lastDay = day
            }
            if case .message(let row) = event.entry, row.id == firstUnreadID { result.append(.newMessages) }
            result.append(event.entry)
        }
        return withTails(result)
    }

    /// Хвостик — только у первого пузыря подряд с одной стороны, как в WhatsApp (владелец 16.10); разделитель дня и
    /// «Новые сообщения» начинают группу заново. Имя отправителя группы — только у первого сообщения подряд от него.
    static func withTails(_ entries: [ChatTimelineEntry]) -> [ChatTimelineEntry] {
        // Сторона предыдущего пузыря (`true` — своё); nil — перед ним разделитель или начало ленты.
        var previousMine: Bool?
        // Отправитель предыдущего сообщения группы: имя показывается только у первого подряд.
        var previousSender: String?
        return entries.map { entry in
            switch entry {
            case .message(var row):
                row.showsTail = previousMine != row.isMine
                if let sender = row.senderMemberID, sender == previousSender { row.senderName = nil }
                previousMine = row.isMine
                previousSender = row.senderMemberID
                return .message(row)
            case .call(var item):
                item.showsTail = previousMine != item.isMine
                previousMine = item.isMine
                previousSender = nil
                return .call(item)
            case .day, .newMessages, .service:
                // Разделитель дня, «Новые сообщения» и строка таймера рвут серию хвостиков и имён отправителя.
                previousMine = nil
                previousSender = nil
                return entry
            }
        }
    }

    /// Заголовок дня: «Сегодня», «Вчера», дата без года (год — если не текущий).
    static func dayTitle(_ day: Date, now: Date, calendar: Calendar) -> String {
        if calendar.isDate(day, inSameDayAs: now) { return L10n.Chat.dayToday }
        if let yesterday = calendar.date(byAdding: .day, value: -1, to: now), calendar.isDate(day, inSameDayAs: yesterday) {
            return L10n.Chat.dayYesterday
        }
        // Формат дня по языку устройства.
        let sameYear = calendar.component(.year, from: day) == calendar.component(.year, from: now)
        let style = Date.FormatStyle(calendar: calendar, timeZone: calendar.timeZone).day().month(.abbreviated)
        return sameYear ? day.formatted(style) : day.formatted(style.year())
    }
}

/// Поиск по чату (Ф9c).
extension ChatTimelineBuilder {
    /// Сообщения, где запрос есть в тексте (без учёта регистра); удалённые, строки таймера и отложенные
    /// (их в ленте ещё нет, C-0069) не ищутся.
    static func matching(_ messages: [ChatMessage], query: String) -> [ChatMessage] {
        // Запрос без пробелов по краям.
        let needle = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !needle.isEmpty else { return [] }
        return messages.filter { message in
            guard !message.deleted, !message.isService, !message.isUnsent else { return false }
            return [message.text].compactMap { $0 }.contains { $0.localizedCaseInsensitiveContains(needle) }
        }
    }
}
