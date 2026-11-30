//
//  CallAudioRouteOption.swift
//  Inly · Сервисы / Аудио
//
//  Что делает: пункт меню «Звук» звонка — маршрут, вид устройства (значок и подпись) и имя устройства.
//  Зачем: план «Общение», фаза 5 (владелец 12.10, «как в WhatsApp»); подпись и символ — CallAudioRouteOption+Display.
//  Связи: CallAudioRouteCatalog, CallViewModel, CallAudioRouteOption+Display.
//

import Foundation

/// Пункт меню «Звук».
struct CallAudioRouteOption: Identifiable, Equatable {
    /// Вид устройства (значок и подпись).
    enum Kind: Equatable {
        /// «Телефон» — у уха.
        case receiver
        /// «Динамик».
        case speaker
        /// Проводные наушники или USB.
        case wired
        /// Bluetooth-гарнитура.
        case bluetooth
        /// Наушники AirPods.
        case airPods
        /// Очки Meta (HFP).
        case glasses
        /// Машина (CarPlay, громкая связь).
        case car
    }

    /// Маршрут пункта.
    let route: CallAudioRoute
    /// Вид устройства.
    let kind: Kind
    /// Имя устройства (для гарнитур; у «Телефона» и «Динамика» — пусто, подпись даёт вид).
    let deviceName: String

    /// Идентификатор — маршрут.
    var id: CallAudioRoute { route }
}
