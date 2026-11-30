//
//  CallSignalTransport.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: протокол сокета сигналинга — подключиться по адресу с токеном, слать и получать текстовые кадры и
//  узнать код закрытия. Бинарных кадров нет: звук и видео идут только в WebRTC (C-0029).
//  Зачем: CallSignalClient, DeviceChannel и CallEngine тестируются на фейке без сети (FakeCallTransport); боевой —
//  CallWebSocket.
//  Связи: CallWebSocket, CallSignalClient, DeviceChannel.
//

import Foundation

/// Сокет сигналинга звонка.
@MainActor
protocol CallSignalTransport: AnyObject {
    /// Сокет открыт (главный поток).
    var onOpen: (() -> Void)? { get set }
    /// Текстовый кадр от сервера (главный поток).
    var onText: ((String) -> Void)? { get set }
    /// Сокет закрыт: код закрытия WebSocket (4001…, 1006 — обрыв) и причина (главный поток).
    var onClose: ((Int, String) -> Void)? { get set }
    /// Подключается к `url` с подпротоколами `inly-call-v1` и `token`.
    func connect(url: URL, token: String)
    /// Текстовый кадр.
    func sendText(_ text: String)
    /// Закрывает сокет без `onClose`.
    func close()
}
