//
//  SosModels.swift
//  Inly · SOS
//
//  Что делает: сохраняемые данные SOS и состояния доставки (C-0117).
//  Зачем: после перезапуска отбой должен найти всех, кому уходил SOS.
//  Связи: SosService, SosScreen; на Android — SosService.kt, SosStore.kt.
//

import Foundation

/// Сохранённое на этом iPhone.
struct SavedSos: Codable, Equatable {
    /// Выбранные контакты в порядке выбора.
    var people: [String] = []
    /// Прикладывать точку.
    var place = false
    /// Последний SOS.
    var alert: SavedSosAlert?
}

/// Последний SOS.
struct SavedSosAlert: Codable, Equatable {
    /// Номер.
    let id: String
    /// Кому уходил.
    let people: [String]
    /// Отбой дан.
    var ended = false
    /// Сообщения с точкой: контакт и id. После отбоя неотправленные убираются.
    var places: [String: String] = [:]
}

/// Что с точкой.
enum SosPlace: Equatable {
    /// Не прикладываем.
    case none
    /// Ищем.
    case searching
    /// Уходит следом.
    case added
    /// Не нашли или нельзя.
    case missing
}

/// Доставка одному человеку.
enum SosStatus: Equatable {
    /// Уходит.
    case sending
    /// Ждёт сети, уйдёт сам.
    case waiting
    /// Сервер отказал.
    case failed
    /// Сервер принял.
    case sent
    /// Дошло до телефона.
    case delivered
    /// Прочитано.
    case read
    /// Сообщение удалено.
    case gone

    /// Сервер принял.
    var arrived: Bool { self == .sent || self == .delivered || self == .read }
}
