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
    /// Нет сети или ответ не разобрать.
    static let network = GroupCallError(code: "network")
}
