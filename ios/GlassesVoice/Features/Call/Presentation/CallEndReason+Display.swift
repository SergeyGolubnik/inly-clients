//
//  CallEndReason+Display.swift
//  Inly · Звонок · Отображение
//
//  Что делает: текст причины конца звонка для экрана «Звонок завершён»; блок не называется («Не удалось дозвониться…»).
//  Зачем: план «Общение» §5 сценарий 7 — понятные причины без технических слов; обычное «положили трубку» — без текста.
//  Связи: CallEndReason, CallViewModel, CallEndedView.
//

import Foundation

/// Текст причины конца звонка.
extension CallEndReason {
    /// Пояснение под «Звонок завершён»; обычное завершение — `nil`.
    var displayText: String? {
        switch self {
        case .hangupCaller, .hangupCallee, .cancelled, .error, .answeredElsewhere: return nil
        case .ringTimeout: return L10n.Call.endedNoAnswer
        case .busy: return L10n.Call.endedBusy
        case .declined: return L10n.Call.endedDeclined
        case .blocked, .unreachable: return L10n.Call.endedUnreachable
        case .waitTimeout: return L10n.Call.endedWaitTimeout
        case .lostConnection: return L10n.Call.endedLostConnection
        case .maxDuration, .freeLimit, .trafficLimit: return L10n.Call.endedMaxDuration
        case .balanceEmpty: return L10n.Call.endedBalanceEmpty
        case .serverShutdown: return L10n.Call.endedServerShutdown
        }
    }
}
