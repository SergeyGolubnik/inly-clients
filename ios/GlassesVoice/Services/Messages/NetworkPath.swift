//
//  NetworkPath.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: следит за сетью телефона: сейчас Wi‑Fi (или кабель) без платного трафика или нет.
//  Зачем: Ф9b — автозагрузка видео и документов «только по Wi‑Fi».
//  Связи: AppContainer (правило автозагрузки для MessagesService), AutoDownloadRule.
//

import Foundation
import Network

/// Сеть телефона.
final class NetworkPath: @unchecked Sendable {
    /// Монитор сети.
    private let monitor = NWPathMonitor()
    /// Сейчас Wi‑Fi без платного трафика (пишется в очереди монитора).
    private var wifi = true
    /// Защита `wifi` между очередью монитора и главным потоком.
    private let lock = NSLock()

    /// Монитор запускается сразу.
    init() {
        monitor.pathUpdateHandler = { [weak self] path in
            guard let self else { return }
            self.lock.lock()
            self.wifi = path.status == .satisfied && !path.isExpensive && !path.isConstrained
            self.lock.unlock()
        }
        monitor.start(queue: DispatchQueue(label: "sova.network-path"))
    }

    /// Сейчас Wi‑Fi (или кабель) без платного трафика.
    var onWiFi: Bool {
        lock.lock()
        defer { lock.unlock() }
        return wifi
    }
}
