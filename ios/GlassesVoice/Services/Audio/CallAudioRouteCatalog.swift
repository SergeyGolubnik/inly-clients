//
//  CallAudioRouteCatalog.swift
//  Inly · Сервисы / Аудио
//
//  Что делает: меню «Звук» звонка из подключённых устройств — «Телефон» (у уха, только iPhone), «Динамик», проводные
//  наушники, Bluetooth-гарнитура, AirPods, очки Meta (HFP), машина; какой маршрут сейчас и какой ставить при ответе
//  (гарнитура, если подключена, иначе «у уха» или «Динамик» по настройке). Часы и браслеты в меню не попадают.
//  Зачем: план «Общение», фаза 5 (владелец 12.10, «как в WhatsApp»); чистые функции на снимках портов (`AudioPortSnapshot`)
//  проверяются тестами на реальных именах из журналов (ERR-0038), живые значения читает `live…`.
//  Связи: AudioRouting (очки, часы, приоритет гарнитур), CallAudioRoute, CallEngine (маршрут при старте),
//  CallViewModel (меню), CallAudioRouteCatalogTests.
//

import AVFoundation
import UIKit

/// Меню и выбор звука звонка.
enum CallAudioRouteCatalog {
    /// Вид гарнитуры по порту; nil — не гарнитура для звонка (встроенный микрофон, часы, браслет, прочее).
    static func kind(of port: AudioPortSnapshot) -> CallAudioRouteOption.Kind? {
        guard !AudioRouting.isIgnoredAccessory(name: port.name) else { return nil }
        switch port.type {
        case .headsetMic, .usbAudio: return .wired
        case .carAudio: return .car
        case .bluetoothHFP, .bluetoothLE:
            if AudioRouting.looksLikeGlasses(name: port.name) { return .glasses }
            return AudioRouting.matches(AudioRouting.words(of: port.name), phrase: ["airpods"]) ? .airPods : .bluetooth
        default: return nil
        }
    }

    /// Пункты меню: «Телефон» (если есть разговорный динамик), «Динамик», затем гарнитуры (очки первыми).
    static func options(inputs: [AudioPortSnapshot], hasReceiver: Bool) -> [CallAudioRouteOption] {
        // Встроенные пункты.
        var options: [CallAudioRouteOption] = []
        if hasReceiver { options.append(CallAudioRouteOption(route: .receiver, kind: .receiver, deviceName: "")) }
        options.append(CallAudioRouteOption(route: .speaker, kind: .speaker, deviceName: ""))
        // Гарнитуры без повторов uid.
        var seen = Set<String>()
        let headsets = inputs.compactMap { port -> CallAudioRouteOption? in
            guard let kind = kind(of: port), seen.insert(port.uid).inserted else { return nil }
            return CallAudioRouteOption(route: .port(uid: port.uid), kind: kind, deviceName: port.name)
        }
        return options + headsets.sorted { ($0.kind == .glasses ? 0 : 1) < ($1.kind == .glasses ? 0 : 1) }
    }

    /// Маршрут сейчас: вход гарнитуры → она; иначе громкий динамик → «Динамик»; иначе «Телефон».
    static func current(inputs: [AudioPortSnapshot], outputs: [AudioPortSnapshot]) -> CallAudioRoute {
        if let headset = inputs.first(where: { kind(of: $0) != nil }) { return .port(uid: headset.uid) }
        return outputs.contains { $0.type == .builtInSpeaker } ? .speaker : .receiver
    }

    /// Маршрут при старте звонка: подключённая гарнитура (очки → HFP → прочие), иначе «Динамик» по настройке или без
    /// разговорного динамика (iPad), иначе «Телефон».
    static func automatic(inputs: [AudioPortSnapshot], startsOnSpeaker: Bool, hasReceiver: Bool) -> CallAudioRoute {
        // Гарнитуры, пригодные для звонка.
        let headsets = inputs.filter { kind(of: $0) != nil }
        let hfp = headsets.filter { $0.type == .bluetoothHFP }
        if let pick = hfp.first(where: { kind(of: $0) == .glasses }) ?? hfp.first ?? headsets.first { return .port(uid: pick.uid) }
        return startsOnSpeaker || !hasReceiver ? .speaker : .receiver
    }

    // MARK: - Живые значения

    /// У устройства есть разговорный динамик (iPhone; у iPad нет).
    @MainActor static var hasReceiver: Bool { UIDevice.current.userInterfaceIdiom == .phone }

    /// Входы, доступные сейчас.
    static func liveInputs(_ session: AVAudioSession = .sharedInstance()) -> [AudioPortSnapshot] {
        ((session.availableInputs ?? []) + session.currentRoute.inputs).map(AudioPortSnapshot.init)
    }

    /// Меню «Звук» сейчас.
    @MainActor static func liveOptions(_ session: AVAudioSession = .sharedInstance()) -> [CallAudioRouteOption] {
        options(inputs: liveInputs(session), hasReceiver: hasReceiver)
    }

    /// Маршрут сейчас.
    static func liveCurrent(_ session: AVAudioSession = .sharedInstance()) -> CallAudioRoute {
        current(inputs: session.currentRoute.inputs.map(AudioPortSnapshot.init), outputs: session.currentRoute.outputs.map(AudioPortSnapshot.init))
    }
}
