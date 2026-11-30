//
//  CallAudioRoute.swift
//  Inly · Сервисы / Аудио
//
//  Что делает: куда идёт звук звонка — «Телефон» (разговорный динамик у уха), «Динамик» (громкая связь) или
//  конкретная гарнитура по uid порта (проводные, Bluetooth, AirPods, очки Meta как HFP, машина).
//  Зачем: план «Общение», фаза 5 (владелец 12.10, «как в WhatsApp»): выбор звука в звонке; звук звонка применяет его
//  в `selectCallRoute`, меню собирает CallAudioRouteCatalog.
//  Связи: WebRTCCallAudio (`start(route:)`, `selectCallRoute`), CallAudioRouteCatalog, CallEngine, CallViewModel.
//

import Foundation

/// Звук звонка.
enum CallAudioRoute: Hashable {
    /// «Телефон»: разговорный динамик и микрофон iPhone (у уха).
    case receiver
    /// «Динамик»: громкая связь iPhone.
    case speaker
    /// Гарнитура по uid её входа (AVAudioSessionPortDescription.uid).
    case port(uid: String)

    /// Строка для журнала (по-русски, без имён устройств — они в описании маршрута).
    static func describe(_ route: CallAudioRoute) -> String {
        switch route {
        case .receiver: return "«Телефон» (у уха)" // журнал
        case .speaker: return "«Динамик»" // журнал
        case .port: return "гарнитура" // журнал
        }
    }
}
