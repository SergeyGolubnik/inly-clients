//
//  CallFailure.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: отказ до или во время набора — по стабильному `code` сервера (backend/API.md «Общение») и местные
//  причины (нет микрофона, сервер не настроен, сеть).
//  Зачем: экран звонка показывает лист «Баланс» с «Позвонить без перевода» на `balance_low`, «Сейчас много звонков» с
//  `retry_after_s` и т. д. (§5 сценарии 2, 6, 7); тексты — в `CallFailure+Display` (фаза 4).
//  Связи: BackendSessionClient+Calls, CallEngine.
//

import Foundation

/// Отказ звонка.
enum CallFailure: Error, Equatable {
    /// Звонки выключены на сервере (`calls_off`).
    case callsOff
    /// Денег нет на перевод (`balance_empty`).
    case balanceEmpty
    /// Денег мало на перевод — можно позвонить без перевода (`balance_low`).
    case balanceLow
    /// Перевод на этот язык в звонках недоступен (`language_unavailable`).
    case languageUnavailable
    /// Дозвониться нельзя (`callee_unreachable`; блок не называется).
    case unreachable
    /// Собеседник уже в звонке (`call_busy`).
    case busy
    /// У этого iPhone уже идёт звонок (`caller_busy`, 13.10; раньше — тот же `call_busy`, и текст говорил про собеседника).
    case callerBusy
    /// Сервер на пределе ёмкости (`server_busy`); через сколько секунд повторить.
    case serverBusy(retryAfter: Int)
    /// Слишком много звонков за час (`too_many_calls`).
    case tooManyCalls(retryAfter: Int)
    /// Защита бесплатных звонков или трафика (`free_call_limit`, `traffic_limit`).
    case freeLimit(retryAfter: Int)
    /// Ссылка или приглашение больше не действует (`invite_expired`, `invite_used`).
    case linkExpired
    /// Звонок уже закончился (`call_ended`).
    case callEnded
    /// Дневной потолок бесплатного расхода (`free_daily_cap`).
    case freeDailyCap
    /// Нет разрешения на микрофон.
    case microphoneDenied
    /// Сервер Inly не настроен (режим без сервера).
    case notConfigured
    /// Нет сети или сервер не ответил; текст — для журнала.
    case network(String)
    /// Другой отказ сервера: `code` и статус.
    case server(code: String, status: Int)

    /// Отказ по ответу сервера: статус, `code`, `retry_after_s`.
    static func from(status: Int, code: String?, retryAfter: Int?) -> CallFailure {
        // Через сколько повторить (по умолчанию — минута).
        let after = retryAfter ?? 60
        switch code {
        case "calls_off": return .callsOff
        case "balance_empty": return .balanceEmpty
        case "balance_low": return .balanceLow
        case "language_unavailable": return .languageUnavailable
        case "callee_unreachable": return .unreachable
        case "call_busy": return .busy
        case "caller_busy": return .callerBusy
        case "server_busy": return .serverBusy(retryAfter: after)
        case "too_many_calls": return .tooManyCalls(retryAfter: after)
        case "free_call_limit", "traffic_limit": return .freeLimit(retryAfter: after)
        case "invite_expired", "invite_used": return .linkExpired
        case "call_ended": return .callEnded
        case "free_daily_cap": return .freeDailyCap
        default: return .server(code: code ?? "http_\(status)", status: status)
        }
    }
}
