//
//  CallWebSocket.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: боевой сокет на `URLSessionWebSocketTask`: подпротоколы `inly-call-v1` (сигналинг звонка; или
//  `inly-device-v1` канала устройства сообщений, 2.0-B) + токен устройства (токен не в адресе — не попадает в журналы
//  nginx), цикл приёма, код закрытия сервера (4001/4004/4009…) наружу. Бинарные кадры сервера молча выбрасываются:
//  звук и видео идут только в WebRTC (C-0029).
//  Зачем: план «Общение», §4.4; ping сервера (каждые 25 с) URLSession отвечает сам.
//  Связи: CallSignalTransport, CallSignalClient, DeviceChannel.
//

import Foundation

/// Сокет на URLSession.
@MainActor
final class CallWebSocket: NSObject, CallSignalTransport, URLSessionWebSocketDelegate {
    /// Сокет открыт.
    var onOpen: (() -> Void)?
    /// Текстовый кадр.
    var onText: ((String) -> Void)?
    /// Сокет закрыт (код, причина).
    var onClose: ((Int, String) -> Void)?
    /// Сессия URL с этим объектом в роли делегата.
    private var session: URLSession?
    /// Текущая задача сокета.
    private var task: URLSessionWebSocketTask?
    /// Закрытие сообщено (один раз на подключение).
    private var finished = false
    /// Первый подпротокол рукопожатия: сигналинг звонка или канал устройства сообщений (`inly-device-v1`, 2.0-B).
    private let subprotocol: String

    /// Сокет с подпротоколом `subprotocol` (по умолчанию — сигналинг звонка).
    init(subprotocol: String = CallTuning.signalProtocol) {
        self.subprotocol = subprotocol
        super.init()
    }

    /// Подключается к серверу.
    func connect(url: URL, token: String) {
        close()
        finished = false
        // Сессия с делегатом на главной очереди.
        let session = URLSession(configuration: .default, delegate: self, delegateQueue: .main)
        // Задача сокета с подпротоколами (первый — наш, второй — токен).
        let task = session.webSocketTask(with: url, protocols: [subprotocol, token])
        task.maximumMessageSize = 64 * 1024
        self.session = session
        self.task = task
        task.resume()
        receive(on: task)
    }

    /// Текстовый кадр.
    func sendText(_ text: String) {
        task?.send(.string(text)) { _ in }
    }

    /// Закрытие без колбэка.
    func close() {
        finished = true
        task?.cancel(with: .normalClosure, reason: nil)
        task = nil
        session?.invalidateAndCancel()
        session = nil
    }

    // MARK: - URLSessionWebSocketDelegate

    /// Рукопожатие прошло.
    nonisolated func urlSession(_ session: URLSession, webSocketTask: URLSessionWebSocketTask, didOpenWithProtocol protocol: String?) {
        MainActor.assumeIsolated {
            guard webSocketTask === task else { return }
            onOpen?()
        }
    }

    /// Сервер закрыл сокет кадром close.
    nonisolated func urlSession(_ session: URLSession, webSocketTask: URLSessionWebSocketTask,
                                didCloseWith closeCode: URLSessionWebSocketTask.CloseCode, reason: Data?) {
        MainActor.assumeIsolated {
            guard webSocketTask === task else { return }
            finish(code: closeCode.rawValue, reason: reason.flatMap { String(data: $0, encoding: .utf8) } ?? "")
        }
    }

    /// Задача закончилась ошибкой (обрыв сети, отказ рукопожатия).
    nonisolated func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        MainActor.assumeIsolated {
            guard task === self.task else { return }
            // Код закрытия, если сервер его прислал, иначе 1006 (обрыв).
            let code = (task as? URLSessionWebSocketTask)?.closeCode.rawValue ?? 0
            finish(code: code > 0 ? code : 1006, reason: error?.localizedDescription ?? "")
        }
    }

    // MARK: - Private

    /// Цикл приёма: следующий кадр запрашивается после разбора текущего. Бинарные кадры сервера не нужны —
    /// звук и видео идут только в WebRTC (C-0029).
    private func receive(on task: URLSessionWebSocketTask) {
        task.receive { [weak self] result in
            Task { @MainActor [weak self] in
                guard let self, task === self.task else { return }
                switch result {
                case .success(.string(let text)): self.onText?(text)
                case .success: break
                case .failure: return
                }
                self.receive(on: task)
            }
        }
    }

    /// Сообщает о закрытии один раз — после кадров, которые уже приняты, но ещё не разобраны: их разбор идёт задачей
    /// главного актора, а делегат закрытия — сразу, и закрытие обгоняло последний `state ended` сервера (ERR-0203, 12.10).
    private func finish(code: Int, reason: String) {
        guard !finished else { return }
        finished = true
        Task { @MainActor [weak self] in self?.onClose?(code, reason) }
    }
}
