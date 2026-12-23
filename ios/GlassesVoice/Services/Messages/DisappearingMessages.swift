//
//  DisappearingMessages.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: исчезающие сообщения (C-0068, ADR-075): таймер чата (личный — по последней сервисной строке `svc: "dt"`,
//  группа — открытое `disappear_s`), локальная строка о смене таймера группы и чистильщик — стирает истёкшие
//  сообщения целиком (текст, файл вложения, закреп) при старте, выходе на передний план, открытии чата, после ленты
//  и будильником на ближайшее истечение.
//  Зачем: срок у каждого сообщения свой (`dt` в содержимом), отсчёт от `created_at` сервера; сервер раньше не стирает —
//  стирают устройства, и делать это нужно и без сети, и пока приложение открыто.
//  Связи: MessagesStore (purgeExpired), MessagesService (чистильщик, таймер чата), GroupsService (смена таймера
//  группы), AppContainer; аналог на Android — DisappearingMessages.kt.
//

import Foundation

/// Смена таймера группы, замеченная после `GET /v1/groups/{id}` (protocol/groups.md § «Исчезающие сообщения»).
struct GroupTimerChange: Equatable {
    /// Группа.
    let groupID: String
    /// Новый таймер, `0` — выключен.
    let seconds: Int
    /// Кто менял (`disappear_by`); nil — неизвестно.
    let byMemberID: String?
    /// Менял я (с этого или другого моего устройства).
    let mine: Bool
}

/// Сроки исчезающих (protocol/groups.md): выкл., 1 день, 7 дней, 30 дней.
enum DisappearTimer {
    /// Сутки, секунды.
    static let day = 86_400
    /// Неделя, секунды.
    static let week = 604_800
    /// 30 дней, секунды.
    static let month = 2_592_000
    /// Варианты листа выбора по порядку.
    static let choices = [0, day, week, month]

    /// Подпись срока: «Выкл.», «1 день», «7 дней», «30 дней»; иной срок (будущие сборки) — «⏱ Nd» днями.
    static func label(_ seconds: Int) -> String {
        switch seconds {
        case ...0: return L10n.Chat.disappearOff
        case day: return L10n.Chat.disappearDay
        case week: return L10n.Chat.disappearWeek
        case month: return L10n.Chat.disappearMonth
        default: return "⏱ \((seconds + day - 1) / day)d"
        }
    }

    /// Текст сервисной строки таймера `message` для ленты и превью: своё — «Ты включил(а)…», чужое с именем `name` —
    /// «Имя включил(а)…», без имени — «Исчезающие сообщения: …»; не строка таймера — nil.
    static func serviceText(_ message: ChatMessage, name: String?) -> String? {
        guard let seconds = message.disappearSet else { return nil }
        let on = seconds > 0
        if message.outgoing { return on ? L10n.Chat.disappearOnYou(label(seconds)) : L10n.Chat.disappearOffYou }
        if let name, !name.isEmpty {
            return on ? L10n.Chat.disappearOnPeer(name, label(seconds)) : L10n.Chat.disappearOffPeer(name)
        }
        return on ? L10n.Chat.disappearOnUnknown(label(seconds)) : L10n.Chat.disappearOffUnknown
    }
}

/// Таймер и строки таймера в истории.
extension MessagesStore {
    /// Таймер чата сейчас: группа — `groupTimer`, личный — `dt` последней сервисной строки; `0` — выкл.
    func chatTimer(_ contactID: String, groupTimer: (String) -> Int) -> Int {
        if let groupID = GroupChat.groupID(contactID) { return groupTimer(groupID) }
        return messages(for: contactID).filter(\.isService)
            .max { ($0.createdAt, $0.seq ?? Int.max) < ($1.createdAt, $1.seq ?? Int.max) }?.disappearSet ?? 0
    }

    /// Строка «таймер группы изменён» в ленту группы в момент `now` (локальная: сервер её не знает).
    func noteGroupTimer(_ change: GroupTimerChange, now: Date) {
        let id = "dt-\(UUID().uuidString.lowercased())"
        var message = ChatMessage(id: id, contactID: GroupChat.key(change.groupID), outgoing: change.mine, createdAt: now)
        message.readAt = now
        message.senderMemberID = change.byMemberID
        message.disappearSet = change.seconds
        insert(message)
    }

    /// Ближайшее истечение по всей истории: исчезающее или конец трансляции (C-0118); nil — ждать нечего.
    func nextExpiry() -> Date? {
        archive.chats.values.joined().lazy.flatMap { message in
            [message.expiresAt, message.location.flatMap { $0.isLive && !$0.ended ? $0.until : nil }]
        }.compactMap { $0 }.min()
    }

    /// Завершает трансляции, срок которых вышел к `now`: координаты стираются и у получателя (C-0118).
    func finishOverdue(now: Date) {
        for (contactID, list) in archive.chats {
            for message in list where message.location?.isOverdue(now) == true {
                update(id: message.id, contactID: contactID) { $0.location = $0.location?.finished() }
            }
        }
    }
}

/// Чистильщик исчезающих: `purge` — сейчас; будильник — задача до ближайшего истечения, переставляется после каждой
/// записи истории. Сон телефона задерживает будильник — поэтому ещё при старте, выходе на передний план и открытии чата.
@MainActor
final class DisappearingCleaner {
    /// История.
    private let store: MessagesStore
    /// Часы.
    private let now: () -> Date
    /// Ожидание будильника (тесты подменяют, чтобы не ждать по стенным часам — ERR-0110).
    private let sleep: (TimeInterval) async throws -> Void
    /// Стёрто: id чата и сообщений — снять закреп.
    var onPurged: ((String, [String]) -> Void)?
    /// Будильник; nil — не стоит.
    private var alarm: Task<Void, Never>?
    /// На когда стоит будильник.
    private var alarmAt: Date?
    /// Журнал.
    private let log = AppLog.shared

    /// Чистильщик истории `store` по часам `now`.
    init(store: MessagesStore, now: @escaping () -> Date,
         sleep: @escaping (TimeInterval) async throws -> Void = { try await Task.sleep(nanoseconds: UInt64(max(0, $0) * 1_000_000_000)) }) {
        self.store = store
        self.now = now
        self.sleep = sleep
    }

    /// Стирает истёкшие сейчас, снимает их закреп и ставит будильник на следующее.
    func purge() {
        store.finishOverdue(now: now())
        let gone = store.purgeExpired(now: now())
        if !gone.isEmpty {
            for (contactID, ids) in gone { onPurged?(contactID, ids) }
            log.note(.talk, "сообщения: исчезли — \(gone.values.reduce(0) { $0 + $1.count })")
        }
        reschedule()
    }

    /// Будильник на ближайшее истечение; уже стоит на то же время — не трогается.
    func reschedule() {
        let next = store.nextExpiry()
        guard next != alarmAt || alarm == nil else { return }
        stop()
        guard let next else { return }
        alarmAt = next
        let wait = next.timeIntervalSince(now())
        alarm = Task { @MainActor [weak self, sleep] in
            // Часы могут отставать от ожидания: после будильника purge сам переставит его на оставшееся.
            if wait > 0 { try? await sleep(wait) }
            guard !Task.isCancelled, let self else { return }
            self.alarm = nil
            self.alarmAt = nil
            self.purge()
        }
    }

    /// Снять будильник (уход в фон, тесты).
    func stop() {
        alarm?.cancel()
        alarm = nil
        alarmAt = nil
    }
}
