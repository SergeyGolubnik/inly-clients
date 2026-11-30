//
//  CallSignalClient.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: клиент сигналинга звонка поверх сокета: подключение с токеном устройства, команды и разбор сигналов,
//  переподключение при обрыве (0,5 / 1 / 2 / 4 с, в пределах 30 с — как grace на сервере) тем же токеном; отказ
//  сервера по коду (4001 токен, 4004 звонок закончен, 4009 занят, 4503 выключено) — без повторов. Бинарных кадров
//  нет: звук и видео идут только в WebRTC (C-0029, ADR-015), пришедшие бинарные кадры сокет выбрасывает молча.
//  Зачем: план «Общение», §4.2 «Ноги»: обрыв сокета не рвёт звонок, сокет жив как сигналинг.
//  Связи: CallSignalTransport (CallWebSocket / фейк), CallSignal, CallCommand, CallEngine; тесты CallSignalClientTests.
//

import Foundation

/// Клиент сигналинга звонка.
@MainActor
final class CallSignalClient {
    /// Состояние соединения с сервером сигналинга.
    enum Link: Equatable {
        /// Не подключались или закрыто нами.
        case closed
        /// Подключаемся (первый раз).
        case connecting
        /// На связи.
        case open
        /// Переподключаемся после обрыва.
        case reconnecting
        /// Сервер отказал (код закрытия 4xxx) или grace вышел — повторов не будет.
        case refused(code: Int)
    }

    /// Состояние соединения.
    private(set) var link: Link = .closed
    /// Сигнал сервера (главный поток).
    var onSignal: ((CallSignal) -> Void)?
    /// Состояние соединения изменилось.
    var onLink: ((Link) -> Void)?
    /// Сокет.
    private let transport: any CallSignalTransport
    /// Пауза перед попыткой (тесты задают нулевые).
    private let delays: [TimeInterval]
    /// Сколько пытаться переподключиться (с).
    private let grace: TimeInterval
    /// Адрес и токен текущего звонка.
    private var target: (url: URL, token: String)?
    /// Номер попытки переподключения.
    private var attempt = 0
    /// Когда связь оборвалась (для grace).
    private var lostAt: Date?
    /// Отложенная попытка переподключения.
    private var retryTask: Task<Void, Never>?
    /// Журнал.
    private let log = AppLog.shared

    /// Клиент над сокетом `transport`.
    init(transport: any CallSignalTransport, delays: [TimeInterval] = CallTuning.reconnectDelays, grace: TimeInterval = CallTuning.reconnectGrace) {
        self.transport = transport
        self.delays = delays
        self.grace = grace
        transport.onOpen = { [weak self] in self?.opened() }
        transport.onText = { [weak self] text in self?.received(text) }
        transport.onClose = { [weak self] code, reason in self?.closed(code: code, reason: reason) }
    }

    /// Подключается к сокету сигналинга звонка.
    func connect(url: URL, token: String) {
        target = (url, token)
        attempt = 0
        lostAt = nil
        set(.connecting)
        transport.connect(url: url, token: token)
    }

    /// Команда серверу; без связи — теряется (повторяемые команды дублирует HTTP в CallEngine).
    func send(_ command: CallCommand) {
        guard link == .open else { return }
        transport.sendText(command.text)
    }

    /// Закрывает соединение (конец звонка).
    func close() {
        retryTask?.cancel()
        retryTask = nil
        target = nil
        transport.close()
        set(.closed)
    }

    // MARK: - Private

    /// Сокет открылся.
    private func opened() {
        if attempt > 0 { log.note(.talk, "звонок: связь восстановлена (попытка \(attempt))") }
        attempt = 0
        lostAt = nil
        set(.open)
    }

    /// Текстовый кадр: сигнал.
    private func received(_ text: String) {
        guard let data = text.data(using: .utf8),
              let object = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
              let signal = CallSignal.parse(object) else { return }
        onSignal?(signal)
    }

    /// Сокет закрылся: отказ сервера — без повторов, обрыв — переподключение в пределах grace.
    private func closed(code: Int, reason: String) {
        guard target != nil else { return }
        if (4000..<5000).contains(code) || code == 1000 {
            log.note(.talk, "звонок: сервер закрыл соединение (\(code) \(reason))")
            target = nil
            set(.refused(code: code))
            return
        }
        lostAt = lostAt ?? Date()
        if Date().timeIntervalSince(lostAt ?? Date()) >= grace {
            log.note(.talk, "звонок: связь не восстановилась за \(Int(grace)) с")
            target = nil
            set(.refused(code: code))
            return
        }
        set(.reconnecting)
        // Пауза перед этой попыткой.
        let delay = delays.isEmpty ? 0 : delays[min(attempt, delays.count - 1)]
        attempt += 1
        retryTask?.cancel()
        retryTask = Task { @MainActor [weak self] in
            if delay > 0 { try? await Task.sleep(nanoseconds: UInt64(delay * 1_000_000_000)) }
            guard let self, !Task.isCancelled, let target = self.target else { return }
            self.transport.connect(url: target.url, token: target.token)
        }
    }

    /// Новое состояние соединения.
    private func set(_ value: Link) {
        guard link != value else { return }
        link = value
        onLink?(value)
    }
}
