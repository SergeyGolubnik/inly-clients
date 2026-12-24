//
//  LiveLocationController.swift
//  Inly · Геопозиция
//
//  Что делает: трансляции геопозиции этого iPhone (C-0118): начало, точки, остановка, автоматический конец, перезапуск.
//  Зачем: передача идёт только по просьбе человека и прекращается по сроку, кнопке, выходу из группы, удалению чата или
//  отзыву разрешения. Правила те же, что на Android (ADR-105).
//  Связи: MessagesService, SealedMessagesBackend.updateLocation, LocationSource, LiveJournal, ChatGeo, AppRootViewModel.
//

import CoreLocation
import Foundation
import Observation

/// Кому сейчас можно передавать точку.
@MainActor
struct LiveAudience {
    /// Чат доступен: контакт не удалён и не заблокирован, в группе я состою.
    let allows: (String) -> Bool
    /// Состав группы по ключу чата без меня; nil — личный чат.
    let members: (String) -> Set<String>?
}

/// Трансляции этого телефона.
@MainActor
@Observable
final class LiveLocationController {
    /// Все записи журнала: идущие и ждущие отправки конца.
    private(set) var shares: [LiveShare]
    /// Начато при этом запуске или приложение уже открывали: до этого система точек в фоне не даёт.
    private(set) var resumed = false

    /// Источник точек (нужен и листу отправки).
    @ObservationIgnored let source: any LocationSource
    /// Сообщения: история, сервер и часы.
    @ObservationIgnored private let messages: MessagesService
    /// Журнал на диске.
    @ObservationIgnored private let journal: LiveJournal
    /// Доступность чатов.
    @ObservationIgnored private let audience: LiveAudience
    /// Повторы по времени; тесты двигают их сами.
    @ObservationIgnored private let runsLoops: Bool

    /// Последняя отправленная точка и время попытки.
    private struct Sent {
        /// Точка; nil — ещё ни одной.
        var fix: LocationFix?
        /// Когда пытались.
        var at: Date
    }

    /// Последняя точка телефона.
    @ObservationIgnored private var latest: LocationFix?
    /// Что и когда ушло последним по каждой трансляции.
    @ObservationIgnored private var sent: [String: Sent] = [:]
    /// Одна отправка за раз: точки и конец не обгоняют друг друга.
    @ObservationIgnored private var tail: Task<Void, Never>?
    /// Точки и проверки, пока есть идущие.
    @ObservationIgnored private var broadcast: [Task<Void, Never>] = []
    /// Повтор отправки конца.
    @ObservationIgnored private var finishing: Task<Void, Never>?
    /// Следим за историей и составом.
    @ObservationIgnored private var watching = false

    /// Журнал читается сразу; точки пойдут только после `onForeground`.
    init(messages: MessagesService, source: any LocationSource, journal: LiveJournal, audience: LiveAudience, runsLoops: Bool = true) {
        self.messages = messages
        self.source = source
        self.journal = journal
        self.audience = audience
        self.runsLoops = runsLoops
        shares = journal.read()
        // Данные аккаунта стёрты: сообщать о конце некому и не от кого.
        messages.store.onErased = { [weak self] in self?.change { $0 = [] } }
        update()
    }

    /// Идущие сейчас.
    var running: [LiveShare] { resumed ? shares.filter { !$0.stopped } : [] }

    /// Идущая в чате.
    func running(in contactID: String) -> LiveShare? { running.first { $0.contactID == contactID } }

    // MARK: - Действия человека

    /// Разовая точка.
    func send(to contactID: String, text: String, _ fix: LocationFix) async -> MessageFailure? {
        await messages.sendLocation(text: text, to: contactID, Self.point(fix))
    }

    /// Трансляция на `seconds` с точки `fix`; прежняя в этом чате останавливается.
    /// `onQueued` получает id трансляции до отправки: по нему её останавливает отбой SOS.
    func start(in contactID: String, text: String, _ fix: LocationFix, seconds: Int,
               onQueued: (String) -> Void = { _ in }) async -> MessageFailure? {
        guard ChatLocation.durations.contains(seconds) else { return .rejected }
        shares.filter { $0.contactID == contactID && !$0.stopped }.forEach { stop($0.clientID) }
        latest = fix
        let until = messages.now().addingTimeInterval(TimeInterval(seconds))
        var location = Self.point(fix)
        location.liveSeconds = seconds
        location.until = until
        return await messages.sendLocation(text: text, to: contactID, location) { clientID in
            sent[clientID] = Sent(fix: fix, at: messages.now())
            resumed = true
            change { $0.append(LiveShare(clientID: clientID, contactID: contactID, text: text, seconds: seconds, until: until)) }
            onQueued(clientID)
        }
    }

    /// Останавливает трансляцию.
    func stop(_ clientID: String) {
        guard let share = shares.first(where: { $0.clientID == clientID && !$0.stopped }) else { return }
        // Сначала журнал: даже если процесс умрёт сейчас, конец уйдёт после запуска.
        change { list in
            for index in list.indices where list[index].clientID == clientID { list[index].stopped = true }
        }
        messages.store.update(id: clientID, contactID: share.contactID) { $0.location = $0.location?.finished() }
        AppLog.shared.note(.talk, "геопозиция: трансляция остановлена")
    }

    /// Останавливает все.
    func stopAll() { shares.filter { !$0.stopped }.forEach { stop($0.clientID) } }

    /// Приложение на переднем плане: продолжить идущие, досказать о конце остановленных.
    func onForeground() {
        if shares.contains(where: { !$0.stopped }), !source.access().isAllowed { stopAll() }
        resumed = true
        reconcile()
        update()
        if shares.contains(where: \.stopped) { Task { await finishStopped() } }
    }

    // MARK: - Журнал и повторы

    /// Меняет журнал, пишет его на диск и заводит нужные повторы.
    private func change(_ edit: (inout [LiveShare]) -> Void) {
        let before = shares
        edit(&shares)
        guard shares != before else { return }
        journal.write(shares)
        update()
    }

    /// Повторы нужны, пока есть чем заняться.
    private func update() {
        guard runsLoops else { return }
        if running.isEmpty {
            broadcast.forEach { $0.cancel() }
            broadcast = []
        } else if broadcast.isEmpty {
            let fixes = source.fixes(background: true)
            broadcast = [
                Task { [weak self] in
                    for await fix in fixes { await self?.take(fix) }
                },
                Task { [weak self] in
                    while !Task.isCancelled {
                        try? await Task.sleep(for: .seconds(Self.tickSeconds))
                        guard !Task.isCancelled else { return }
                        await self?.tick()
                    }
                },
            ]
        }
        if !shares.contains(where: \.stopped) {
            finishing?.cancel()
            finishing = nil
        } else if finishing == nil {
            finishing = Task { [weak self] in
                while !Task.isCancelled {
                    await self?.finishStopped()
                    try? await Task.sleep(for: .seconds(Self.retrySeconds))
                }
            }
        }
        watch()
    }

    /// Причина исчезла (строка удалена, контакт заблокирован, группа покинута) — сверяемся сразу, а не по часам.
    private func watch() {
        guard !watching, shares.contains(where: { !$0.stopped }) else { return }
        watching = true
        withObservationTracking {
            for share in shares where !share.stopped {
                _ = messages.store.message(id: share.clientID, contactID: share.contactID)
                _ = audience.allows(share.contactID)
            }
        } onChange: { [weak self] in
            Task { @MainActor in
                guard let self else { return }
                self.watching = false
                self.reconcile()
                self.watch()
            }
        }
    }

    /// Проверка разрешения, сроков и «пульса».
    func tick() async {
        if !source.access().isAllowed { stopAll() }
        reconcile()
        await offerAll()
    }

    /// Новая точка телефона. Система шлёт их раз в секунду — лишние не разбираем.
    func take(_ fix: LocationFix) async {
        if let latest, fix.at.timeIntervalSince(latest.at) < Self.fixSeconds { return }
        latest = fix
        await offerAll()
    }

    /// Сверяет трансляции с историей и составом: причина исчезла — передача прекращается.
    func reconcile() {
        let now = messages.now()
        for share in shares where !share.stopped {
            guard let row = messages.store.message(id: share.clientID, contactID: share.contactID), !row.deleted,
                  row.location?.isRunning(now) == true, audience.allows(share.contactID) else {
                stop(share.clientID)
                continue
            }
            guard share.messageID == nil, row.delivery == .sent else { continue }
            // Сервер принял начало: запоминаем id и состав группы — новичкам точка не уходит.
            let members = GroupChat.isGroup(share.contactID) ? audience.members(share.contactID) ?? [] : nil
            change { list in
                for index in list.indices where list[index].clientID == share.clientID {
                    list[index].messageID = row.id
                    list[index].members = members
                }
            }
        }
    }

    // MARK: - Отправка

    /// Ставит работу в очередь и ждёт её.
    private func serial(_ work: @escaping @MainActor () async -> Void) async {
        let previous = tail
        let task = Task { @MainActor in
            await previous?.value
            await work()
        }
        tail = task
        await task.value
    }

    /// Последняя точка — всем идущим, кому пора.
    private func offerAll() async {
        await serial { [self] in
            for share in running { await offer(share) }
        }
    }

    /// Отправляет последнюю точку, если пора.
    private func offer(_ share: LiveShare) async {
        let now = messages.now()
        guard let fix = latest, Self.isDue(sent[share.clientID]?.fix, sent[share.clientID]?.at, fix, now),
              // Пока ждали очереди, трансляцию могли остановить.
              shares.contains(where: { $0.clientID == share.clientID && !$0.stopped }),
              let row = messages.store.message(id: share.clientID, contactID: share.contactID), let known = row.location else { return }
        var point = Self.point(fix)
        point.liveSeconds = share.seconds
        let next = known.updated(by: point)
        guard !next.ended else { return }
        guard let id = share.messageID else {
            // Начало ещё в очереди: когда сеть вернётся, уйдёт свежая точка.
            sent[share.clientID] = Sent(fix: fix, at: now)
            show(share, next)
            return
        }
        sent[share.clientID] = Sent(fix: sent[share.clientID]?.fix, at: now)
        do {
            try await messages.backend.updateLocation(update(share, id, next, members: share.members))
            sent[share.clientID] = Sent(fix: fix, at: now)
            show(share, next)
        } catch {
            guard MessageFailure(error).endsSharing else { return }
            AppLog.shared.note(.talk, "геопозиция: сервер отказал, трансляция завершена")
            change { $0.removeAll { $0.clientID == share.clientID } }
            messages.store.update(id: share.clientID, contactID: share.contactID) { $0.location = $0.location?.finished() }
        }
    }

    /// Своя карточка показывает то, что видят собеседники. Остановленную не оживляем.
    private func show(_ share: LiveShare, _ next: ChatLocation) {
        messages.store.update(id: share.clientID, contactID: share.contactID) { $0.location = $0.location?.updated(by: next) }
    }

    /// Сообщает собеседникам о конце остановленных; без сети остаётся в журнале до следующей попытки.
    func finishStopped() async {
        await serial { [self] in
            for share in shares where share.stopped {
                guard await finished(share) else { continue }
                sent[share.clientID] = nil
                change { $0.removeAll { $0.clientID == share.clientID } }
            }
        }
    }

    /// О конце больше сообщать не нужно: ушло, некому или поздно.
    private func finished(_ share: LiveShare) async -> Bool {
        let now = messages.now()
        let row = messages.store.message(id: share.clientID, contactID: share.contactID)
        guard let id = share.messageID ?? (row?.delivery == .sent ? row?.id : nil) else {
            // Начало не принято: строки уже нет или она уйдёт из очереди сразу завершённой.
            return row == nil || share.until <= now
        }
        // Удалено у всех — сервер стёр сам; давно кончилось — получатель завершил показ сам.
        if row?.deleted == true || now > share.until.addingTimeInterval(Self.keepSeconds) { return true }
        let members = share.members ?? audience.members(share.contactID)
        let end = ChatLocation(at: now, liveSeconds: share.seconds, ended: true)
        do {
            try await messages.backend.updateLocation(update(share, id, end, members: members))
            return true
        } catch {
            return MessageFailure(error).endsSharing
        }
    }

    /// Правка сообщения трансляции.
    private func update(_ share: LiveShare, _ id: String, _ location: ChatLocation, members: Set<String>?) -> LocationUpdate {
        LocationUpdate(id: id, clientID: share.clientID, contactID: share.contactID, text: share.text, location: location,
                       members: members)
    }

    // MARK: - Правила

    /// Реже этого точки системы не разбираем, с.
    static let fixSeconds: TimeInterval = 5
    /// Проверка срока и «пульса», с.
    static let tickSeconds: TimeInterval = 15
    /// Повтор отправки конца без сети, с.
    static let retrySeconds: TimeInterval = 30
    /// Чаще этого точки не уходят, с.
    static let minGapSeconds: TimeInterval = 15
    /// Без движения точка подтверждается раз в столько секунд.
    static let pulseSeconds: TimeInterval = 120
    /// Сдвиг, заметный на карте, м.
    static let minShiftMeters: Double = 20
    /// Сколько пытаться сообщить о конце после срока, с: получатель завершает показ сам.
    static let keepSeconds: TimeInterval = 86_400

    /// Точка телефона в виде разовой геопозиции: координаты округлены.
    static func point(_ fix: LocationFix) -> ChatLocation {
        ChatLocation(latitude: ChatLocation.rounded(fix.latitude), longitude: ChatLocation.rounded(fix.longitude),
                     accuracy: fix.accuracy.map { min(max($0, 0), ChatLocation.maxAccuracy) }, at: fix.at)
    }

    /// Пора ли слать `fix` после точки `last`, отправленной в `at`.
    static func isDue(_ last: LocationFix?, _ at: Date?, _ fix: LocationFix, _ now: Date) -> Bool {
        guard let at else { return true }
        let gap = now.timeIntervalSince(at)
        guard gap >= minGapSeconds else { return false }
        guard let last else { return true }
        // Новой точки нет — повторять старую незачем: получатель видит её возраст.
        guard fix.at > last.at else { return false }
        let moved = CLLocation(latitude: last.latitude, longitude: last.longitude)
            .distance(from: CLLocation(latitude: fix.latitude, longitude: fix.longitude))
        return gap >= pulseSeconds || moved >= minShiftMeters
    }
}

/// Отказ, после которого трансляция не продолжится.
private extension MessageFailure {
    /// Повтор не поможет: сообщения или доступа больше нет. Сеть, перегрузка и смена устройств — временное.
    var endsSharing: Bool {
        switch self {
        case .notFound, .rejected, .peerBlocked, .peerDeleted: return true
        case .server(_, let status): return [400, 403, 404, 410].contains(status)
        default: return false
        }
    }
}
