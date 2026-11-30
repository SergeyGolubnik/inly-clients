//
//  VideoTransport.swift
//  Inly · Сервисы / Видео
//
//  Что делает: чем идёт видео звонка — только WebRTC (P2P или TURN). Реле видео (кадры H.264 через WSS) убрано
//  в C-0029 Ф2, значение осталось для поля `video { transport }` в сигналинге.
//  Зачем: план 2026-10-17-video-calls, §4.10.
//  Связи: VideoCallSession, CallVideoControlling, CallSignal (`video { transport }`).
//

import Foundation

/// Транспорт видео звонка.
enum VideoTransport: String, Equatable {
    /// WebRTC: P2P или через TURN.
    case webrtc
}
