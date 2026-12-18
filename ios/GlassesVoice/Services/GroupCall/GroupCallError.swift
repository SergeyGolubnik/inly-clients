//
//  GroupCallError.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: отказ маршрута группового звонка — код протокола (`group_call_full`, `group_call_ended`, …) или
//  `network`; экран показывает текст по коду.
//  Зачем: одна ошибка для всех маршрутов и экранов; коды — protocol/errors.json.
//  Связи: BackendGroupCalls, GroupCallManager (`error`).
//

import Foundation

/// Отказ маршрута группового звонка: код протокола (`group_call_full`, …) или `network`.
struct GroupCallError: Error, Equatable {
    /// Код ошибки.
    let code: String
    /// HTTP-статус, если получен ответ.
    var status: Int?
    /// Прямой отказ сервера останавливает передачу сразу, даже когда нет стандартного JSON.
    var deniesAccess: Bool {
        ["group_forbidden", "group_not_found", "unauthorized"].contains(code) || [401, 403, 404, 410].contains(status ?? 0)
    }
    /// Нет сети или ответ не разобрать.
    static let network = GroupCallError(code: "network")
}
