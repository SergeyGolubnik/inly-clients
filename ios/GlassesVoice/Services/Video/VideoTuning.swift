//
//  VideoTuning.swift
//  Inly · Сервисы / Видео
//
//  Что делает: числа видеозвонка — камера, ICE (таймаут по умолчанию, если сервер его не прислал, и сколько раз
//  перезапускать), сбор статистики пути.
//  Зачем: план 2026-10-17-video-calls (Ф3): одно место для чисел, общих для сессии и peer connection. Чисел видео по
//  сокету больше нет: реле видео убрано (C-0029).
//  Связи: VideoCallSession, VideoCallSession+Peer, CallVideoContext.
//

import Foundation

/// Числа видеозвонка.
enum VideoTuning {
    /// Камера: желаемая ширина кадра (ближайший формат камеры).
    static let cameraWidth = 640
    /// Камера: желаемая высота кадра.
    static let cameraHeight = 480
    /// Камера: частота кадров не выше.
    static let cameraFrameRate = 30
    /// ICE: таймаут по умолчанию (с), если сервер не прислал `ice_timeout_s` (ICE_TIMEOUT_S сервера).
    static let iceTimeout: TimeInterval = 8
    /// ICE: публичный STUN, если сервер не отдал ICE-серверы (P2P за простым NAT; без ICE — звука нет, ADR-015).
    static let fallbackStun = ["stun:inly.chat:3478"]
    /// ICE: перезапусков после провала (второй провал — звонок завершается, реле видео нет, C-0029 Ф2).
    static let iceRestarts = 1
    /// Сбор статистики пути (с после соединения ICE): выбранная пара кандидатов к этому времени уже известна.
    static let pathProbeDelay: TimeInterval = 1
}
