//
//  CallAudioRouteOption+Display.swift
//  Inly · Звонок · Отображение
//
//  Что делает: подпись и символ пункта меню «Звук»: «Телефон», «Динамик», «Наушники»; гарнитуры — именем устройства
//  (AirPods, очки Meta, машина, Bluetooth) со своим символом.
//  Зачем: план «Общение», фаза 5 — меню как в мессенджерах; строки — только L10n (ADR-0009).
//  Связи: CallAudioRouteOption (CallAudioRouteCatalog), CallViewModel, InlyAudioRouteButton.
//

import Foundation

/// Подпись и символ пункта «Звук».
extension CallAudioRouteOption {
    /// Подпись пункта.
    var displayName: String {
        switch kind {
        case .receiver: return L10n.Call.routePhone
        case .speaker: return L10n.Call.routeSpeaker
        case .wired: return L10n.Call.routeWired
        case .bluetooth, .airPods, .glasses, .car: return deviceName
        }
    }

    /// Символ пункта.
    var symbol: String {
        switch kind {
        case .receiver: return InlySymbol.phone
        case .speaker: return InlySymbol.speaker
        case .wired: return InlySymbol.headset
        case .bluetooth: return InlySymbol.bluetoothHeadset
        case .airPods: return InlySymbol.airpods
        case .glasses: return InlySymbol.glasses
        case .car: return InlySymbol.car
        }
    }
}
