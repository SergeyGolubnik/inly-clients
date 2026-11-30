//
//  DeviceChannel.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: канал устройства `GET /v1/ws`, пока приложение открыто: подключение с подпротоколом `inly-device-v1` и
//  токеном, разбор кадров в `DeviceChannelEvent`, отправка «печатает…», переподключение с паузами 1–30 с; отказ
//  сервера «сообщения выключены» (4503) — без повторов до следующего запуска канала.
//  Зачем: 2.0-B, Ф9 — «печатает…», «в сети» и «забери ленту» без опроса сервера; ничего не хранится.
//  Связи: CallSignalTransport (CallWebSocket с подпротоколом канала, фейк в тестах), DeviceChannelTicket,
//  DeviceChannelEvent, MessagesService.
//

import Foundation

/// Канал устройства.
@MainActor
final class DeviceChannel {
    /// Кадр сервера (главный поток).
    var onEvent: ((DeviceChannelEvent) -> Void)?
    /// Канал открылся (после переподключения — забрать ленту).
    var onOpen: (() -> Void)?
    /// Канал открыт.
    private(set) var isOpen = false

    /// Сокет.
    private let transport: any CallSignalTransport
    /// Адрес и токен (с регистрацией, если её не было).
    private let ticket: @MainActor () async throws -> DeviceChannelTicket
    /// Паузы переподключения (тесты задают нулевые).
    private let delays: [TimeInterval]
    /// Канал нужен (приложение открыто).
    private var wanted = false
    /// Номер попытки.
    private var attempt = 0
    /// Отложенная попытка.
    private var retryTask: Task<Void, Never>?
    /// Журнал.
    private let log = AppLog.shared

    /// Код закрытия «сообщения выключены на сервере».
    static let closeMessagesOff = 4503

    /// Канал над сокетом `transport` и источником адреса `ticket`.
    init(transport: any CallSignalTransport, ticket: @escaping @MainActor () async throws -> DeviceChannelTicket,
         delays: [TimeInterval] = MessagesTuning.reconnectDelays) {
        self.transport = transport
        self.ticket = ticket
        self.delays = delays
        transport.onOpen = { [weak self] in self?.opened() }
        transport.onText = { [weak self] text in self?.received(text) }
        transport.onClose = { [weak self] code, _ in self?.closed(code: code) }
    }

    /// Подключиться (повтор, пока канал нужен, — ничего не делает).
    func start() {
        guard !wanted else { return }
        wanted = true
        attempt = 0
        connect()
    }

    /// Отключиться (уход в фон).
    func stop() {
        wanted = false
        retryTask?.cancel()
        retryTask = nil
        transport.close()
        isOpen = false
    }

    /// Кадр серверу (только когда открыт; «печатает…» не копится).
    func send(_ object: [String: Any]) {
        guard isOpen, let data = try? JSONSerialization.data(withJSONObject: object, options: [.sortedKeys]),
              let text = String(data: data, encoding: .utf8) else { return }
        transport.sendText(text)
    }

    // MARK: - Внутреннее

    /// Берёт адрес и подключается; ошибка — повтор с паузой.
    private func connect() {
        retryTask?.cancel()
        retryTask = Task { @MainActor [weak self] in
            guard let self else { return }
            do {
                let ticket = try await self.ticket()
                guard self.wanted, !Task.isCancelled else { return }
                self.transport.connect(url: ticket.url, token: ticket.token)
            } catch {
                guard self.wanted else { return }
                self.scheduleRetry()
            }
        }
    }

    /// Открылся.
    private func opened() {
        isOpen = true
        attempt = 0
        onOpen?()
    }

    /// Текстовый кадр.
    private func received(_ text: String) {
        guard let data = text.data(using: .utf8), let object = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
              let event = DeviceChannelEvent.parse(object) else { return }
        onEvent?(event)
    }

    /// Закрылся: «сообщения выключены» — без повторов, остальное — переподключение.
    private func closed(code: Int) {
        isOpen = false
        guard wanted else { return }
        if code == Self.closeMessagesOff {
            log.note(.talk, "сообщения: канал закрыт — сообщения выключены на сервере")
            wanted = false
            return
        }
        scheduleRetry()
    }

    /// Следующая попытка через паузу.
    private func scheduleRetry() {
        // Пауза этой попытки.
        let delay = delays.isEmpty ? 0 : delays[min(attempt, delays.count - 1)]
        attempt += 1
        retryTask?.cancel()
        retryTask = Task { @MainActor [weak self] in
            if delay > 0 { try? await Task.sleep(nanoseconds: UInt64(delay * 1_000_000_000)) }
            guard let self, self.wanted, !Task.isCancelled else { return }
            self.connect()
        }
    }
}
