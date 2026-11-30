//
//  VideoIceConfig.swift
//  Inly · Сервисы / Видео
//
//  Что делает: ICE-серверы звонка из `GET /v1/calls/:id/ice_servers` — адреса STUN/TURN с кредами, сколько ждать
//  соединения ICE до видео через реле и можно ли на реле переходить.
//  Зачем: план 2026-10-17-video-calls (Ф3): TURN Cloudflare и coturn выдаёт сервер (креды короткоживущие), таймаут —
//  настройка сервера (ICE_TIMEOUT_S), не число в коде.
//  Связи: BackendSessionClient+Video (разбор), VideoCallSession (RTCConfiguration); тесты VideoIceConfigTests.
//

import Foundation

/// ICE-серверы звонка.
struct VideoIceConfig: Equatable {
    /// Один сервер ICE: адреса и креды (у STUN кредов нет).
    struct Server: Equatable {
        /// Адреса `stun:` / `turn:` / `turns:`.
        let urls: [String]
        /// Имя TURN.
        let username: String?
        /// Пароль TURN.
        let credential: String?
    }

    /// Серверы по порядку (STUN, затем TURN Cloudflare и coturn).
    let servers: [Server]
    /// Сколько ждать соединения ICE (с), прежде чем молча перейти на видео через реле.
    let iceTimeout: TimeInterval
    /// Сервер разрешает видео через реле.
    let relayFallback: Bool

    /// Разбор ответа сервера; серверы без адресов пропускаются.
    init(json object: [String: Any]) {
        servers = (object["ice_servers"] as? [[String: Any]] ?? []).compactMap { entry in
            // Адреса записи: массив или одна строка.
            let urls = (entry["urls"] as? [String]) ?? (entry["urls"] as? String).map { [$0] } ?? []
            guard !urls.isEmpty else { return nil }
            return Server(urls: urls, username: entry["username"] as? String, credential: entry["credential"] as? String)
        }
        iceTimeout = (object["ice_timeout_s"] as? NSNumber)?.doubleValue ?? VideoTuning.iceTimeout
        relayFallback = object["relay_fallback"] as? Bool ?? true
    }

    /// Готовые серверы (тесты, запасной вариант без сервера).
    init(servers: [Server], iceTimeout: TimeInterval = VideoTuning.iceTimeout, relayFallback: Bool = true) {
        self.servers = servers
        self.iceTimeout = iceTimeout
        self.relayFallback = relayFallback
    }
}
