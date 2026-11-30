//
//  CallEndReason.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: почему звонок закончился — причины сервера (`end_reason`, backend/API.md) и местные (отказ до набора,
//  потеря реле, нет микрофона).
//  Зачем: экран «Звонок завершён» (фаза 4) выбирает текст и кнопку («Перезвонить», «Попросите новый QR») по причине.
//  Связи: CallPhase, CallEngine, CallSignal.
//

import Foundation

/// Причина конца звонка.
enum CallEndReason: String, Equatable, Codable {
    /// Положил звонящий.
    case hangupCaller = "hangup_caller"
    /// Положил собеседник.
    case hangupCallee = "hangup_callee"
    /// Собеседник отклонил.
    case declined
    /// Никто не ответил за CALL_RING_TIMEOUT_S.
    case ringTimeout = "ring_timeout"
    /// Собеседник не открыл ссылку за CALL_WAIT_TIMEOUT_S (ссылка ещё действует).
    case waitTimeout = "wait_timeout"
    /// Звонящий отменил до ответа.
    case cancelled
    /// Собеседник занят.
    case busy
    /// Звонок закончил блок.
    case blocked
    /// Дозвониться нельзя.
    case unreachable
    /// Баланс кончился, а без перевода продолжить нельзя.
    case balanceEmpty = "balance_empty"
    /// Защита бесплатных звонков.
    case freeLimit = "free_limit"
    /// Антибот по трафику реле.
    case trafficLimit = "traffic_limit"
    /// Технический предел длительности звонка.
    case maxDuration = "max_duration"
    /// Связь потеряна и не восстановилась.
    case lostConnection = "lost_connection"
    /// Сервер перезапускался.
    case serverShutdown = "server_shutdown"
    /// Ошибка сервера или приложения.
    case error
    /// Входящий принят на другом устройстве учётной записи (C-0040, ADR-055).
    case answeredElsewhere = "answered_elsewhere"

    /// Причина из строки сервера; неизвестная — `.error`.
    static func from(server value: String?) -> CallEndReason {
        value.flatMap(CallEndReason.init(rawValue:)) ?? .error
    }

    /// После такой причины можно перезвонить по той же ссылке.
    var allowsRecallByLink: Bool { self == .lostConnection || self == .waitTimeout }
}
