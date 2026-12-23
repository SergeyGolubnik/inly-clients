//
//  ChatGeo.swift
//  Inly · Чат с контактом
//
//  Что делает: геопозиция чата (C-0118): лист отправки, точка для предпросмотра, начало и остановка трансляции, карта.
//  Зачем: точка телефона берётся только пока открыт лист; всё остальное делает LiveLocationController.
//  Связи: ContactChatViewModel, ChatLocationSheet, ChatLocationViewer, LiveLocationController.
//

import Foundation
import Observation

/// Геопозиция одного чата.
@MainActor
@Observable
final class ChatGeo {
    /// Открыт лист отправки.
    var sheetShown = false { didSet { if oldValue, !sheetShown { pause() } } }
    /// Сообщение, на котором открыта карта; nil — карты нет.
    var viewerID: String?
    /// Разрешение для листа.
    private(set) var access = LocationAccess.unknown
    /// Геопозиция включена в системе.
    private(set) var enabled = true
    /// Точка для предпросмотра; nil — ещё ищем.
    private(set) var fix: LocationFix?
    /// Идёт отправка: вторая не начинается.
    private(set) var sending = false

    /// Трансляции телефона.
    @ObservationIgnored private let live: LiveLocationController
    /// Чат.
    @ObservationIgnored private let contactID: String
    /// В чат можно писать.
    @ObservationIgnored private let canPost: () -> Bool
    /// Уведомление над полем ввода.
    @ObservationIgnored private let notice: (String) -> Void
    /// Поиск точки для листа.
    @ObservationIgnored private var search: Task<Void, Never>?

    /// Геопозиция чата `contactID`.
    init(live: LiveLocationController, contactID: String, canPost: @escaping () -> Bool, notice: @escaping (String) -> Void) {
        self.live = live
        self.contactID = contactID
        self.canPost = canPost
        self.notice = notice
    }

    /// Своя трансляция в этом чате; nil — не идёт.
    var running: LiveShare? { live.running(in: contactID) }

    /// «Геопозиция» в меню скрепки.
    func open() {
        guard canPost() else { return }
        fix = nil
        access = live.source.access()
        sheetShown = true
        refresh()
    }

    /// Разрешение или настройка могли измениться: спрашиваем систему заново.
    func refresh() {
        guard sheetShown else { return }
        search?.cancel()
        search = Task { [weak self] in
            guard let source = self?.live.source else { return }
            // Лист открыли нажатием «Геопозиция»: зачем разрешение, уже понятно.
            let enabled = await source.isEnabled()
            let access = enabled ? await source.request() : source.access()
            guard !Task.isCancelled, let self else { return }
            self.enabled = enabled
            self.access = access
            for await fix in source.fixes(background: false) {
                guard !Task.isCancelled else { return }
                self.fix = fix
            }
        }
    }

    /// Экран скрыт или лист закрыт: без просьбы человека точки не берём.
    func pause() {
        search?.cancel()
        search = nil
    }

    /// Отправляет показанную точку.
    func send() async {
        await post { live, contactID, fix in
            await live.send(to: contactID, text: L10n.Chat.locationMessagePoint, fix)
        }
    }

    /// Начинает трансляцию на `seconds` секунд с показанной точки.
    func start(seconds: Int) async {
        await post { live, contactID, fix in
            await live.start(in: contactID, text: L10n.Chat.locationMessageLive, fix, seconds: seconds)
        }
    }

    /// Останавливает трансляцию этого чата.
    func stop() { live.running.filter { $0.contactID == contactID }.forEach { live.stop($0.clientID) } }

    /// Одна отправка за раз; лист закрывается сразу: дальше состояние видно в ленте.
    private func post(_ action: (LiveLocationController, String, LocationFix) async -> MessageFailure?) async {
        guard !sending, let fix, canPost() else { return }
        sending = true
        defer { sending = false }
        sheetShown = false
        // Без сети сообщение ждёт в ленте: отдельное уведомление лишнее.
        switch await action(live, contactID, fix) {
        case nil, .network?: break
        default: notice(L10n.Chat.locationFailed)
        }
    }
}
