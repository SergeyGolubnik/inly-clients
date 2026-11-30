//
//  BackendErrorCode.swift
//  Inly · Сервер Inly (iPhone и часы)
//
//  Что делает: постоянные коды ошибок, которые сервер присылает рядом с текстом (`code` в теле ответа).
//  Зачем: приложение показывает свой переведённый текст для известного кода (`ClientError.message(forCode:)`);
//  значения — байт в байт как в server/lib/*.mjs. Остальные коды сервера (bad_request, rate_limited, calls_off …)
//  показываются текстом сервера.
//  Коды биллинга ИИ и поиска Совы (`balance_empty`, `balance_low`, `too_many_*`, `geo_blocked`, `unknown_kind`,
//  `invalid_transaction`, `search_*`) удалены вместе с ИИ: сервер их не возвращает (protocol/CHANGELOG.md, ADR-025).
//  Связи: BackendSessionClient.ClientError; server/lib/app.mjs, server/lib/communication.mjs.
//

import Foundation

/// Код ошибки сервера Inly.
enum BackendErrorCode: String {
    /// Сервер не узнал устройство.
    case unauthorized = "unauthorized"
}
