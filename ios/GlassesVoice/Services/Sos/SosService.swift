//
//  SosService.swift
//  Inly · SOS
//
//  Что делает: ведёт SOS близким (C-0117, ADR-108): отсчёт, отдельное сообщение каждому, точка следом, отбой.
//  Зачем: до конца отсчёта в очереди ничего нет, а после него отправка не зависит от экрана и переживает перезапуск.
//  Связи: MessagesService (sendSos, sendLocation), LocationSource, SosScreen; на Android — SosController.kt;
//  тест — SosServiceTests.
//

import Foundation
import Observation
import UIKit

/// SOS этого телефона.
@MainActor
@Observable
final class SosService {
    /// Больше людей выбрать нельзя.
    static let maxPeople = 10
    /// Отсчёт, секунды.
    static let countdown = 5
    /// Отсчёт с VoiceOver: удержания нет, поэтому времени на отмену больше.
    static let countdownAccessible = 10

    /// Осталось секунд; nil — отсчёта нет.
    private(set) var secondsLeft: Int?
    /// Поиск точки; после перезапуска не продолжается.
    private(set) var place = SosPlace.none
    /// Настройки и последний SOS.
    private(set) var saved: SavedSos

    /// Кому сообщение ещё только встаёт в очередь: это «отправляется», а не «удалено».
    private var leaving: Set<String> = []
    /// Идущий отсчёт.
    @ObservationIgnored private var counting: Task<Void, Never>?
    /// Сообщения.
    @ObservationIgnored private let messages: MessagesService
    /// Трансляции этого iPhone.
    @ObservationIgnored private let live: LiveLocationController
    /// Точки телефона.
    @ObservationIgnored let source: any LocationSource
    /// Настройки.
    @ObservationIgnored private let defaults: UserDefaults
    /// Можно ли сейчас писать контакту.
    @ObservationIgnored private let allows: (String) -> Bool
    /// Часы.
    @ObservationIgnored private let now: () -> Date
    /// Пауза; в тестах короче.
    @ObservationIgnored private let pause: (Duration) async throws -> Void
    /// Сколько искать точку.
    @ObservationIgnored private let search: Duration

    /// Дольше точку не ищем.
    static let searchLimit = Duration.seconds(30)
    /// С такой точностью больше не ждём, метры.
    private static let goodMeters = 100
    /// Срок трансляции при SOS, секунды: самый долгий, раньше её кончает отбой.
    static let liveSeconds = ChatLocation.durations.last ?? 0

    /// Читает сохранённое; ничего не отправляет.
    init(messages: MessagesService, live: LiveLocationController, source: any LocationSource, defaults: UserDefaults,
         allows: @escaping (String) -> Bool,
         now: @escaping () -> Date = Date.init, search: Duration = SosService.searchLimit,
         pause: @escaping (Duration) async throws -> Void = { try await Task.sleep(for: $0) }) {
        self.messages = messages
        self.live = live
        self.source = source
        self.defaults = defaults
        self.allows = allows
        self.now = now
        self.search = search
        self.pause = pause
        // Повреждённая запись — никого не выбрано: случайному человеку SOS не уйдёт.
        saved = defaults.data(forKey: StorageKeys.Defaults.sos).flatMap { try? JSONDecoder().decode(SavedSos.self, from: $0) } ?? SavedSos()
        dropUnsent()
    }

    /// Кто получит: удалённые и заблокированные пропускаются.
    var people: [String] { saved.people.filter(allows) }

    /// Кнопка в «Чатах» включена.
    var showsButton: Bool { saved.hidden != true }

    /// Кнопка в «Чатах»: есть кому слать или SOS не закрыт. Идущий SOS виден и с выключенной кнопкой: нужен отбой.
    var isReady: Bool { isActive || (showsButton && (!people.isEmpty || saved.alert != nil)) }

    /// SOS отправлен и отбоя ещё нет, или идёт отсчёт.
    var isActive: Bool { secondsLeft != nil || saved.alert?.ended == false }

    /// Доставка каждому; после отбоя — доставка отбоя.
    var rows: [(contactID: String, status: SosStatus)] {
        guard let alert = saved.alert else { return [] }
        return alert.people.map { id in
            let message = message(alert.id, alert.ended ? .off : .on, to: id)
            return (id, message.map(Self.status) ?? (leaving.contains(id) ? .sending : .gone))
        }
    }

    /// Выбрать человека или снять выбор.
    func choose(_ contactID: String, _ chosen: Bool) {
        // Удалённые контакты места не занимают.
        let others = people.filter { $0 != contactID }
        if chosen, saved.people.contains(contactID) || others.count >= Self.maxPeople { return }
        change { $0.people = chosen ? others + [contactID] : others }
    }

    /// Прикладывать точку.
    func setWithPlace(_ enabled: Bool) { change { $0.place = enabled } }

    /// Сразу после SOS включать трансляцию местоположения; сильнее одной точки.
    var isLive: Bool { saved.live == true }

    /// Включает трансляцию при SOS.
    func setLive(_ enabled: Bool) { change { $0.live = enabled } }

    /// Показывать кнопку SOS в «Чатах».
    func setButton(_ shown: Bool) { change { $0.hidden = !shown } }

    /// Начинает отсчёт. Идёт SOS или некому слать — ничего.
    func arm(seconds: Int) {
        let people = people
        guard !isActive, !people.isEmpty else { return }
        secondsLeft = seconds
        // Приложение могли свернуть сразу после нажатия: система даёт время закончить.
        let finish = Self.background()
        counting = Task {
            do {
                for rest in stride(from: seconds, to: 0, by: -1) {
                    secondsLeft = rest
                    try await pause(.seconds(1))
                    try Task.checkCancellation()
                }
            } catch {
                finish()
                return
            }
            secondsLeft = nil
            counting = nil
            // С этого места отмены нет, есть отбой.
            await fire(people)
            finish()
        }
    }

    /// Отмена отсчёта: ничего не уходило.
    func disarm() {
        counting?.cancel()
        counting = nil
        secondsLeft = nil
    }

    /// Сначала запись о SOS, потом сообщения: после перезапуска отбой найдёт всех.
    private func fire(_ people: [String]) async {
        let alert = SavedSosAlert(id: UUID().uuidString.lowercased(), people: Array(people.prefix(Self.maxPeople)))
        place = .none
        leaving = Set(alert.people)
        change { $0.alert = alert }
        AppLog.shared.note(.talk, "sos: отправка, получателей \(alert.people.count)")
        async let texts: Void = send(L10n.Sos.textOn, .at(.on, id: alert.id, date: now()), to: alert.people)
        if isLive || saved.place { await sendPlace(alert, live: isLive) }
        await texts
    }

    /// Отдельное сообщение каждому: сбой у одного не держит остальных.
    private func send(_ text: String, _ mark: SosMark, to people: [String]) async {
        leaving = Set(people)
        await withTaskGroup(of: Void.self) { group in
            for id in people {
                group.addTask { @MainActor in
                    await self.messages.sendSos(text: text, to: id, mark)
                    self.leaving.remove(id)
                }
            }
        }
        dropUnsent()
    }

    /// Точка или трансляция ищется уже после SOS и не задерживает его; отбой раньше точки её отменяет.
    private func sendPlace(_ alert: SavedSosAlert, live isLive: Bool) async {
        place = .searching
        let fix = source.access().isAllowed ? await findPlace() : nil
        guard saved.alert?.id == alert.id, saved.alert?.ended == false else {
            place = .none
            return
        }
        guard let fix else {
            place = .missing
            return
        }
        place = isLive ? .live : .added
        await withTaskGroup(of: Void.self) { group in
            for id in alert.people {
                group.addTask { @MainActor in
                    if isLive {
                        _ = await self.live.start(in: id, text: L10n.Chat.locationMessageLive, fix, seconds: Self.liveSeconds) { row in
                            self.remember(row, of: alert, for: id)
                        }
                    } else {
                        await self.messages.sendLocation(text: "📍 " + L10n.Chat.locationTitle, to: id,
                                                         LiveLocationController.point(fix)) { row in
                            self.remember(row, of: alert, for: id)
                        }
                    }
                }
            }
        }
        dropUnsent()
    }

    /// Точка или трансляция встала в очередь: отбой её уберёт или остановит. Отбой уже был — останавливаем сразу.
    private func remember(_ row: String, of alert: SavedSosAlert, for id: String) {
        change { if $0.alert?.id == alert.id { $0.alert?.places[id] = row } }
        if saved.alert?.id != alert.id || saved.alert?.ended == true { live.stop(row) }
    }

    /// Точная точка сразу, иначе лучшая за `search`.
    private func findPlace() async -> LocationFix? {
        guard await source.isEnabled() else { return nil }
        let points = source.fixes(background: true)
        let reading = Task { @MainActor in
            var best: LocationFix?
            for await fix in points {
                if (fix.accuracy ?? .max) <= (best?.accuracy ?? .max) { best = fix }
                if (fix.accuracy ?? .max) <= Self.goodMeters { break }
            }
            return best
        }
        let limit = Task {
            try? await Task.sleep(for: search)
            reading.cancel()
        }
        defer { limit.cancel() }
        return await reading.value
    }

    /// «Я в порядке»: отбой идёт и тем, кому SOS «не отправлен» — ответ сервера мог потеряться (ADR-108).
    func standDown() {
        guard let alert = saved.alert, !alert.ended else { return }
        leaving = Set(alert.people)
        change { $0.alert?.ended = true }
        dropUnsent()
        let finish = Self.background()
        Task {
            await send(L10n.Sos.textOff, .at(.off, id: alert.id, date: now()), to: alert.people)
            finish()
        }
    }

    /// После отбоя трансляции кончаются, а неотправленные SOS и точка убираются, иначе они ушли бы при появлении сети.
    private func dropUnsent() {
        guard let alert = saved.alert, alert.ended else { return }
        alert.places.values.forEach(live.stop)
        for id in alert.people {
            let place = alert.places[id].flatMap { messages.store.message(id: $0, contactID: id) }
            for row in [message(alert.id, .on, to: id), place].compactMap({ $0 }) where row.delivery == .failed {
                messages.deleteForMe(messageID: row.id, contactID: id)
            }
        }
    }

    /// Повтор неотправленного тем же сообщением.
    func retry() {
        guard let alert = saved.alert else { return }
        for id in alert.people {
            guard let row = message(alert.id, alert.ended ? .off : .on, to: id), row.delivery == .failed else { continue }
            Task {
                await messages.retry(messageID: row.id, contactID: id)
                dropUnsent()
            }
        }
    }

    /// Закрыть законченный SOS.
    func finish() {
        if saved.alert?.ended == true { change { $0.alert = nil } }
    }

    /// Моё сообщение этого SOS.
    private func message(_ id: String, _ kind: SosMark.Kind, to contactID: String) -> ChatMessage? {
        messages.store.messages(for: contactID).last { $0.outgoing && $0.displaySos?.id == id && $0.displaySos?.kind == kind }
    }

    /// Состояние по сообщению.
    private static func status(_ message: ChatMessage) -> SosStatus {
        switch message.delivery {
        case .sending: return .sending
        case .failed: return message.failureCode == "network" ? .waiting : .failed
        case .sent:
            if message.readAt != nil { return .read }
            return message.deliveredAt != nil ? .delivered : .sent
        }
    }

    /// Меняет и сразу сохраняет.
    private func change(_ edit: (inout SavedSos) -> Void) {
        edit(&saved)
        defaults.set(try? JSONEncoder().encode(saved), forKey: StorageKeys.Defaults.sos)
    }

    /// Время в фоне; результат — закончить.
    private static func background() -> () -> Void {
        var task = UIBackgroundTaskIdentifier.invalid
        let end = {
            guard task != .invalid else { return }
            UIApplication.shared.endBackgroundTask(task)
            task = .invalid
        }
        task = UIApplication.shared.beginBackgroundTask(withName: "inly.sos", expirationHandler: end)
        return end
    }
}
