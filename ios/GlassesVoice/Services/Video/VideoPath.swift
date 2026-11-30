//
//  VideoPath.swift
//  Inly · Сервисы / Видео
//
//  Что делает: путь видео звонка для статистики сервера — напрямую (p2p), через TURN Cloudflare, через coturn, через
//  TURN без провайдера или через наше реле; определяется по выбранной паре кандидатов ICE.
//  Зачем: план 2026-10-17-video-calls, §4.10 п. 3: доля путей в `calls.mjs stats` и алерт, если реле > 25 %.
//  Связи: VideoCallSession (статистика WebRTC → путь → `video_path`); тесты VideoPathTests.
//

import Foundation

/// Путь видео звонка.
enum VideoPath: String, Equatable {
    /// Напрямую (host / srflx / prflx с обеих сторон).
    case p2p
    /// Через TURN, провайдер не определён (TURN у собеседника).
    case turn
    /// Через TURN Cloudflare.
    case turnCloudflare = "turn-cloudflare"
    /// Через coturn на нашем сервере.
    case turnCoturn = "turn-coturn"
    /// Через наше реле (ICE не соединился).
    case relay

    /// Путь по выбранной паре: тип своего кандидата и адрес его TURN, тип кандидата собеседника.
    static func classify(localType: String?, localURL: String?, remoteType: String?) -> VideoPath {
        if localType == "relay" {
            // Адрес TURN своего кандидата.
            let url = (localURL ?? "").lowercased()
            if url.contains("cloudflare") { return .turnCloudflare }
            if url.contains("inly.chat") { return .turnCoturn }
            return .turn
        }
        return remoteType == "relay" ? .turn : .p2p
    }
}
