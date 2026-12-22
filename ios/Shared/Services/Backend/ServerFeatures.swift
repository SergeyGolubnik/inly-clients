//
//  ServerFeatures.swift
//  Inly · Сервер (iPhone)
//
//  Что делает: держит последние флаги возможностей сервера и отдаёт их экранам: звонки, чат, вложения, видео, CallKit.
//  Флаги — из подписанного `GET /v1/config` (C-0010, `ServerDirectory`); `refresh()` обновляет конфиг, `keepFresh()` —
//  при старте и раз в 6 ч. Свой сервер разработчика (DEBUG) — флаги его `/v1/config` без подписи, адреса не берутся.
//  Зачем: кошелька в Inly нет (ADR-025) — доступность функций читается только из флагов сервера, без баланса.
//  Связи: ServerDirectory, ClientConfig, BackendSessionClient.features(), BackendFeatures, AppContainer (создаёт, `refresh` при `settingsChanged`),
//  CommunicationViewModel, ContactChatViewModel, CallSetupViewModel, RootViewModel.
//

import Foundation
import Observation

/// Флаги возможностей сервера.
@MainActor
@Observable
final class ServerFeatures {
    /// Последние флаги (пусто — сервер ещё не ответил).
    private(set) var current = BackendFeatures()
    /// Без кэша до конца первой проверки выключенные по умолчанию флаги ещё не означают отказ.
    private(set) var isAwaitingInitialConfig = true
    /// Запуск приложения и чтение настроек могут одновременно запросить один конфиг.
    @ObservationIgnored private var pendingRefreshes = 0
    /// Клиент сервера на момент запроса (nil — сервер не настроен).
    @ObservationIgnored private let client: () -> BackendSessionClient?
    /// CallKit включён на сервере (`features.callkit`) — флаг запоминает контейнер.
    @ObservationIgnored var onCallKit: ((Bool) -> Void)?
    /// Флаги обновились с сервера (контейнер будит сообщения — ERR-0065).
    @ObservationIgnored var onRefresh: (() -> Void)?

    /// Каталог адресов с подписанным конфигом.
    @ObservationIgnored private let directory: ServerDirectory
    /// Цикл обновления раз в 6 ч.
    @ObservationIgnored private var loop: Task<Void, Never>?

    /// Флаги поверх фабрики клиентов и каталога адресов.
    init(client: @escaping () -> BackendSessionClient?, directory: ServerDirectory = .shared) {
        self.client = client
        self.directory = directory
        if let config = directory.current { apply(BackendFeatures(config: config)) }
    }

    /// Звонки разрешены сервером.
    var callsAvailable: Bool { current.callsAvailable }
    /// Сообщения разрешены сервером.
    var messagesAvailable: Bool { current.messagesAvailable }
    /// Вложения в сообщениях разрешены сервером.
    var attachmentsAvailable: Bool { current.attachmentsAvailable }
    /// Видеозвонки разрешены сервером.
    var videoCallsAvailable: Bool { current.videoCallsAvailable }
    /// Предел длины сообщения (знаков).
    var messageMaxChars: Int { current.messageMaxChars }
    /// Предел файла вложения (байт).
    var attachmentMaxBytes: Int { current.attachmentMaxBytes }

    /// Принимает флаги из кэша, сети или заглушки.
    func apply(_ features: BackendFeatures) {
        current = features
        isAwaitingInitialConfig = false
    }

    /// Флаги заданы вручную (DEBUG `-stubBackend`) — сеть их не перезаписывает.
    @ObservationIgnored var isPinned = false

    /// Обновляет конфиг и флаги; ошибка сети или неподписанный конфиг оставляют прежние.
    func refresh() async {
        pendingRefreshes += 1
        defer {
            // Повторный запрос каталог пропускает сразу. Не завершаем ожидание раньше самого запроса.
            pendingRefreshes -= 1
            if pendingRefreshes == 0 { isAwaitingInitialConfig = false }
        }
        // Клиента нет — превью и хост тестов: без сети.
        guard !isPinned, let backend = client() else { return }
        // Флаги: из подписанного конфига каталога или (свой адрес разработчика) из конфига этого сервера.
        let features: BackendFeatures
        if directory.knows(backend.baseURL) {
            await directory.refresh()
            guard let config = directory.current else { return }
            features = BackendFeatures(config: config)
        } else {
            guard let own = try? await backend.features() else { return }
            features = own
        }
        apply(features)
        onCallKit?(features.callKitAvailable)
        onRefresh?()
    }

    /// Обновление раз в 6 ч, пока живёт приложение (первое — `refresh()` при старте); повторный вызов не плодит циклов.
    func keepFresh() {
        guard loop == nil else { return }
        loop = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(for: ServerDirectory.refreshPeriod)
                await self?.refresh()
            }
        }
    }
}
