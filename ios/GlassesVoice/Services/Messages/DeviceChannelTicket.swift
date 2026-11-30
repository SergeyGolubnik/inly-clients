//
//  DeviceChannelTicket.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: куда и с чем подключать канал устройства: адрес `wss://<хост>/v1/ws` и токен устройства (уходит
//  подпротоколом, не в адресе — не попадает в журналы nginx).
//  Зачем: 2.0-B, Ф9 — «печатает…», «в сети» и «забери ленту» без опроса сервера.
//  Связи: BackendSessionClient+Messages, DeviceChannel, MessagesService.
//

import Foundation

/// Подключение канала устройства.
struct DeviceChannelTicket: Equatable {
    /// Адрес WebSocket.
    let url: URL
    /// Токен устройства.
    let token: String
}
