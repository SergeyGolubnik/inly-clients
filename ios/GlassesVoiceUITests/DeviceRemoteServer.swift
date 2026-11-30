//
//  DeviceRemoteServer.swift
//  Inly · UI-тесты
//
//  Что делает: приёмник команд «пульта» внутри раннера UI-тестов на iPhone — крошечный HTTP-сервер (POST с JSON,
//  ответ JSON) и запасной канал через файл `Documents/remote/cmd.json` в контейнере раннера.
//  Зачем: приёмка на устройстве без рук (владелец 12.10) — Mac шлёт команды по туннелю Xcode (USB), без Wi‑Fi и VPN;
//  если туннель недоступен процессам Mac, команды кладутся файлом через `devicectl device copy to`.
//  Связи: DeviceRemoteTests.swift (цикл), DeviceRemoteRunner.swift (исполнение), Scripts/device-remote.mjs (Mac).
//  Осторожно: один клиент за раз; ответ HTTP ждёт, пока главный поток теста исполнит команду.
//

import Foundation
import Network

/// Приёмник команд пульта: сеть и файл → очередь главного потока → ответ тем же каналом.
final class DeviceRemoteServer: @unchecked Sendable {
    /// Принятая команда и способ вернуть ответ отправителю.
    typealias Pending = (body: Data, reply: @Sendable (Data) -> Void)

    /// Порт, на котором раннер ждёт Mac.
    static let port: UInt16 = 8790

    /// Слушатель входящих соединений.
    private var listener: NWListener?
    /// Очередь сети.
    private let queue = DispatchQueue(label: "remote.server")
    /// Замок очереди команд.
    private let lock = NSLock()
    /// Команды из сети, ещё не взятые тестом.
    private var inbox: [Pending] = []
    /// Папка файлового канала в контейнере раннера.
    private let folder: URL

    /// Готовит папку файлового канала.
    init() {
        let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        folder = documents.appendingPathComponent("remote", isDirectory: true)
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    /// Запускает слушатель на `port` всех интерфейсов (туннель Xcode — один из них).
    func start() throws {
        guard let port = NWEndpoint.Port(rawValue: Self.port) else { return }
        let listener = try NWListener(using: .tcp, on: port)
        listener.newConnectionHandler = { [weak self] connection in self?.accept(connection) }
        listener.start(queue: queue)
        self.listener = listener
    }

    /// Следующая команда для теста: сначала из сети, затем из файла; nil — ждать нечего.
    func take() -> Pending? {
        lock.lock()
        let network = inbox.isEmpty ? nil : inbox.removeFirst()
        lock.unlock()
        if let network { return network }
        let command = folder.appendingPathComponent("cmd.json")
        guard let body = try? Data(contentsOf: command) else { return nil }
        try? FileManager.default.removeItem(at: command)
        let answer = folder.appendingPathComponent("res.json")
        return (body, { reply in try? reply.write(to: answer, options: .atomic) })
    }

    /// Принимает соединение и читает запрос.
    private func accept(_ connection: NWConnection) {
        connection.start(queue: queue)
        read(connection, buffer: Data())
    }

    /// Дочитывает заголовок и тело (по `Content-Length`) и ставит команду в очередь.
    private func read(_ connection: NWConnection, buffer: Data) {
        connection.receive(minimumIncompleteLength: 1, maximumLength: 1 << 20) { [weak self] data, _, done, error in
            guard let self else { return }
            var buffer = buffer
            if let data { buffer.append(data) }
            if let body = Self.body(of: buffer) {
                self.lock.lock()
                self.inbox.append((body, { reply in Self.respond(connection, reply) }))
                self.lock.unlock()
            } else if done || error != nil {
                connection.cancel()
            } else {
                self.read(connection, buffer: buffer)
            }
        }
    }

    /// Тело запроса, если оно пришло целиком; nil — ждать ещё данных.
    private static func body(of buffer: Data) -> Data? {
        guard let split = buffer.range(of: Data("\r\n\r\n".utf8)) else { return nil }
        let head = String(decoding: buffer[..<split.lowerBound], as: UTF8.self).lowercased()
        let length = head.split(separator: "\r\n")
            .first { $0.hasPrefix("content-length:") }
            .flatMap { Int($0.dropFirst("content-length:".count).trimmingCharacters(in: .whitespaces)) } ?? 0
        let body = buffer[split.upperBound...]
        return body.count >= length ? Data(body.prefix(length)) : nil
    }

    /// Отправляет ответ JSON и закрывает соединение.
    private static func respond(_ connection: NWConnection, _ reply: Data) {
        let head = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: \(reply.count)\r\n"
            + "Connection: close\r\n\r\n"
        connection.send(content: Data(head.utf8) + reply, completion: .contentProcessed { _ in connection.cancel() })
    }
}
