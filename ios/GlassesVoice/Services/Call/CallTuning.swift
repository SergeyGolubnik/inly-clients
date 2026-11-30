//
//  CallTuning.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: числа звонка в одном месте — протокол сокета сигналинга и паузы переподключения.
//  Зачем: план «Общение» (§4.2, §4.4, 11.10): значения подбираются на iPhone, править — здесь, а не по коду.
//  Связи: CallSignalClient, CallWebSocket, CallEngine.
//

import Foundation

/// Числа звонка.
enum CallTuning {
    /// Подпротокол сокета сигналинга (первый в `Sec-WebSocket-Protocol`, вторым идёт токен устройства).
    static let signalProtocol = "inly-call-v1"
    /// Паузы перед попытками переподключения к сокету (с): 0,5 / 1 / 2 / 4, дальше — по 4 с.
    static let reconnectDelays: [TimeInterval] = [0.5, 1, 2, 4]
    /// Сколько пытаться переподключиться (с) — как CALL_RECONNECT_GRACE_S на сервере.
    static let reconnectGrace: TimeInterval = 30
    /// Сколько ждать `didActivate` после снятия удержания, прежде чем включить звук самим (12.10, iOS 26).
    static let holdResumeFallbackNs: UInt64 = 1_200_000_000
}
