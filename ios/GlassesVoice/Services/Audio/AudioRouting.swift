//
//  AudioRouting.swift
//  Inly · Services/Audio — маршрутизация звука
//
//  Что делает: выбирает микрофон (очки → любая гарнитура → встроенный), распознаёт гарнитуры и лишние
//  аксессуары (часы, браслеты), описывает текущий маршрут для интерфейса и журнала, строит подпись маршрута.
//  Зачем: общие правила маршрута звонка в одном месте. Имя порта — лишь подсказка,
//  а не доказательство модели очков; интерфейс всегда показывает маршрут, который выбрала iOS.
//  Связи: используют маршрут звонка (`WebRTCCallAudio`) и меню звука (`CallAudioRouteCatalog`); использует `AVAudioSession`,
//  `UIDevice`, строки `L10n.Audio`. Файл заморожен (проверен на iPhone, чеклист «20.09»); 12.10 (фаза 5 «Общения»,
//  ERR-0038) имена сравниваются по словам, а не по подстроке — проверка тем же прогоном «20.09».
//
import AVFoundation
import UIKit

/// Помощники маршрута, общие для сервиса push-to-talk и живого конвейера.
/// Имя порта — подсказка, а не доказательство модели очков; интерфейс всегда показывает маршрут, выбранный iOS.
enum AudioRouting {
    /// «iPhone» или «iPad» для встроенных портов (приложение работает на обоих с 18.09).
    static var deviceWord: String { UIDevice.current.userInterfaceIdiom == .pad ? "iPad" : "iPhone" }

    /// Человекочитаемое имя порта для интерфейса: встроенные — локализованно, Bluetooth и CarPlay — имя устройства плюс профиль.
    static func describe(_ port: AVAudioSessionPortDescription) -> String {
        switch port.portType {
        case .builtInMic: return L10n.Audio.portBuiltInMic(deviceWord)
        case .builtInSpeaker: return L10n.Audio.portBuiltInSpeaker(deviceWord)
        case .builtInReceiver: return L10n.Audio.portBuiltInReceiver(deviceWord)
        case .bluetoothHFP: return "\(port.portName) · Bluetooth HFP"
        case .bluetoothA2DP: return "\(port.portName) · Bluetooth A2DP"
        case .bluetoothLE: return "\(port.portName) · Bluetooth LE"
        case .headsetMic: return L10n.Audio.portHeadsetMic
        case .headphones: return L10n.Audio.portHeadphones
        case .carAudio: return "\(port.portName) · CarPlay"
        default: return port.portName
        }
    }

    /// Похоже ли на очки Ray-Ban/Oakley Meta — по имени порта (эвристика, не доказательство модели).
    static func looksLikeGlasses(_ port: AVAudioSessionPortDescription) -> Bool {
        looksLikeGlasses(name: port.portName)
    }

    /// То же по имени — для `dualRouteHeadsetRequest` и тестов без `AVAudioSession` (ERR-0097, 24.09; правила те же).
    /// По словам, а не по подстроке (ERR-0038): «RB Meta 00BH», «Ray-Ban Meta Gen 2», «Oakley Meta HSTN» — очки,
    /// «Metallica Buds» — нет.
    static func looksLikeGlasses(name: String) -> Bool {
        let words = words(of: name) // слова имени в нижнем регистре
        return glassesMarkers.contains { matches(words, phrase: $0) }
    }

    /// Маркеры очков Meta: словами (фраза — подряд идущие слова).
    static let glassesMarkers: [[String]] = [["ray", "ban"], ["rayban"], ["meta"], ["oakley"]]

    /// Слова имени порта в нижнем регистре; разделитель — всё, кроме букв и цифр («Ray-Ban Meta 00BH» → ray, ban, meta, 00bh).
    static func words(of name: String) -> [String] {
        name.lowercased().split { !$0.isLetter && !$0.isNumber }.map(String.init)
    }

    /// Фраза маркера стоит в словах подряд; слово совпадает целиком или с номером модели после маркера («watch7»,
    /// «fit2»), но не с другим словом («bandit», «watchman» — не часы и не браслет, ERR-0038).
    static func matches(_ words: [String], phrase: [String]) -> Bool {
        guard !phrase.isEmpty, words.count >= phrase.count else { return false }
        return (0...(words.count - phrase.count)).contains { start in
            phrase.enumerated().allSatisfy { offset, marker in
                // Слово имени напротив слова маркера.
                let word = words[start + offset]
                return word == marker || (word.hasPrefix(marker) && word.dropFirst(marker.count).allSatisfy(\.isNumber))
            }
        }
    }

    /// Входные порты гарнитуры любого вида: Bluetooth HFP (очки, AirPods, автомобильные комплекты), LE Audio, проводные.
    /// `.carAudio` = CarPlay / громкая связь автомобиля (владелец, 19.09: ассистент в машине).
    static let headsetInputTypes: Set<AVAudioSession.Port> = [.bluetoothHFP, .bluetoothLE, .headsetMic, .usbAudio, .carAudio]
    /// Выходные порты гарнитуры: всё, кроме собственного динамика/разговорного динамика iPhone.
    static let headsetOutputTypes: Set<AVAudioSession.Port> = [.bluetoothHFP, .bluetoothA2DP, .bluetoothLE, .headphones, .usbAudio, .carAudio]

    /// Bluetooth-аксессуары с профилем громкой связи, которые для этого приложения не гарнитура, — умные часы и фитнес-
    /// браслеты (владелец, 19.09: разговор не должен уходить на HUAWEI WATCH; у Apple Watch своё приложение). Сопоставляются
    /// по имени порта; неизвестные аксессуары остаются допустимыми.
    static let ignoredAccessoryMarkers = ["watch", "band", "fitbit", "garmin", "amazfit", "wear os", "galaxy fit", "mi smart"]

    /// Имя аксессуара содержит маркер часов/браслета из `ignoredAccessoryMarkers` — словами (ERR-0038).
    static func isIgnoredAccessory(name: String) -> Bool {
        let words = words(of: name) // слова имени в нижнем регистре
        return ignoredAccessoryMarkers.contains { matches(words, phrase: $0.split(separator: " ").map(String.init)) }
    }

    /// Порт гарнитурного типа, который по имени — часы или браслет; встроенные порты никогда не игнорируются.
    static func isIgnoredAccessory(_ port: AVAudioSessionPortDescription) -> Bool {
        headsetInputTypes.contains(port.portType) || headsetOutputTypes.contains(port.portType)
            ? isIgnoredAccessory(name: port.portName) : false
    }

    /// Сначала HFP-микрофон очков, затем любой другой микрофон гарнитуры (Bluetooth, LE Audio, проводной),
    /// затем встроенный микрофон — используется то, что подключено, очки не обязательны (владелец, 18.09).
    /// Умные часы и браслеты пропускаются (`isIgnoredAccessory`).
    static func preferredInput(in session: AVAudioSession) -> AVAudioSessionPortDescription? {
        let inputs = (session.availableInputs ?? []).filter { !isIgnoredAccessory($0) } // доступные входы без часов/браслетов
        let hfp = inputs.filter { $0.portType == .bluetoothHFP } // кандидаты Bluetooth HFP, среди них ищем очки
        return hfp.first(where: looksLikeGlasses) ?? hfp.first
            ?? inputs.first { headsetInputTypes.contains($0.portType) }
            ?? inputs.first { $0.portType == .builtInMic }
    }

    /// «Два потока» (ERR-0097, 24.09): uid входа гарнитуры, который надо явно запросить у iOS, — только Bluetooth HFP
    /// (CarPlay, USB и проводной вход увели бы основной маршрут со встроенного микрофона; критика 24.09), без часов и
    /// браслетов, очки первыми (владелец, 18.09). nil — просить нечего: подходящего нет или он уже в маршруте (например,
    /// очки, которые iOS выбрала сама). Параметры — простые значения, чтобы проверять без `AVAudioSession`.
    static func dualRouteHeadsetRequest(available: [(type: AVAudioSession.Port, name: String, uid: String)],
                                        routeUIDs: Set<String>) -> String? {
        let hfp = available.filter { $0.type == .bluetoothHFP && !isIgnoredAccessory(name: $0.name) } // HFP без часов/браслетов
        guard let pick = hfp.first(where: { looksLikeGlasses(name: $0.name) }) ?? hfp.first else { return nil }
        return routeUIDs.contains(pick.uid) ? nil : pick.uid
    }

    /// «Два потока» (ERR-0097, ревью 24.09): uid входа гарнитуры, на котором собирать режим. iOS переключает HFP на
    /// запрошенное устройство асинхронно (1–2 с): пока запрошенный (`requestedUID`) не пришёл и ожидания не кончились
    /// (`final` = false) — nil, ждать, даже если в маршруте уже другая гарнитура (иначе движок соберётся на AirPods, а
    /// переход HFP на запрошенные очки оборвёт разговор). Другая гарнитура — только после ожиданий или без запроса.
    /// `route` — входы маршрута: uid и «гарнитура ли» (`isHeadsetInput`).
    static func dualRouteHeadsetInput(route: [(uid: String, isHeadset: Bool)], requestedUID: String?,
                                      final: Bool) -> String? {
        if let requestedUID, route.contains(where: { $0.uid == requestedUID && $0.isHeadset }) { return requestedUID }
        if requestedUID != nil, !final { return nil }
        return route.first(where: { $0.isHeadset })?.uid
    }

    /// «Два потока» (ERR-0097, ревью 24.09): вторая ступень запроса — сбросить предпочтение и попросить снова — только
    /// если оно стояло на этом же входе ещё до старта (первая просьба была холостой) и только после трёх ожиданий
    /// (`attempt` с 0; 2,1 с): настоящую первую просьбу сброс прервал бы посреди перехода A2DP → HFP.
    static func dualRouteShouldReRequest(attempt: Int, alreadyReRequested: Bool, preferredBeforeUID: String?,
                                         candidateUID: String?) -> Bool {
        guard attempt == 2, !alreadyReRequested, let candidateUID else { return false }
        return preferredBeforeUID == candidateUID
    }

    /// Порт — гарнитура (вход или выход гарнитурного типа) и не игнорируемый аксессуар.
    static func isHeadset(_ port: AVAudioSessionPortDescription) -> Bool {
        (headsetInputTypes.contains(port.portType) || headsetOutputTypes.contains(port.portType)) && !isIgnoredAccessory(port)
    }

    /// Порт — микрофон гарнитуры и не игнорируемый аксессуар.
    static func isHeadsetInput(_ port: AVAudioSessionPortDescription) -> Bool {
        headsetInputTypes.contains(port.portType) && !isIgnoredAccessory(port)
    }

    /// Микрофон гарнитуры доступен (подключён — неважно, текущий ли это вход).
    static func hasHeadsetInput(_ session: AVAudioSession) -> Bool {
        (session.availableInputs ?? []).contains(where: isHeadsetInput) || session.currentRoute.inputs.contains(where: isHeadsetInput)
    }

    /// Текущий вход — микрофон гарнитуры (у рта), а не микрофон iPhone.
    static func inputIsHeadset(_ session: AVAudioSession) -> Bool {
        session.currentRoute.inputs.contains(where: isHeadsetInput)
    }

    /// Имя подключённой гарнитуры для интерфейса (имя очков, когда гарнитура — они), nil без гарнитуры.
    static func headsetName(_ session: AVAudioSession) -> String? {
        let ports = (session.availableInputs ?? []) + session.currentRoute.inputs + session.currentRoute.outputs // все известные порты: доступные и текущего маршрута
        return ports.first(where: isHeadset)?.portName
    }

    /// Имена подключённых аксессуаров, которые приложение сознательно не использует (для журнала).
    static func ignoredAccessoryNames(_ session: AVAudioSession) -> [String] {
        let ports = (session.availableInputs ?? []) + session.currentRoute.inputs + session.currentRoute.outputs // все известные порты: доступные и текущего маршрута
        return Array(Set(ports.filter(isIgnoredAccessory).map(\.portName))).sorted()
    }

    /// Подпись маршрута: uid и тип каждого порта, затем частота и число каналов входа — по её смене видно, что маршрут изменился.
    static func signature(of session: AVAudioSession) -> String {
        let route = session.currentRoute // снимок текущего маршрута, чтобы входы и выходы были из одного состояния
        return (route.inputs + route.outputs).map { "\($0.uid):\($0.portType.rawValue)" }.joined(separator: "|")
            + "|\(session.sampleRate)|\(session.inputNumberOfChannels)"
    }

    /// Портовая часть подписи (без частоты и числа каналов).
    static func portSignature(of session: AVAudioSession) -> String { portSignature(signature(of: session)) }
    /// Портовая часть готовой подписи: отбрасывает два последних поля (частоту и число каналов).
    static func portSignature(_ signature: String) -> String {
        signature.split(separator: "|", omittingEmptySubsequences: false).dropLast(2).joined(separator: "|")
    }

    /// Описание текущих входов для интерфейса через запятую; `placeholder`, если входов нет.
    static func inputDescription(_ session: AVAudioSession, placeholder: String) -> String {
        let inputs = session.currentRoute.inputs // входы текущего маршрута
        return inputs.isEmpty ? placeholder : inputs.map(describe).joined(separator: ", ")
    }

    /// Описание текущих выходов для интерфейса через запятую; `placeholder`, если выходов нет.
    static func outputDescription(_ session: AVAudioSession, placeholder: String) -> String {
        let outputs = session.currentRoute.outputs // выходы текущего маршрута
        return outputs.isEmpty ? placeholder : outputs.map(describe).joined(separator: ", ")
    }
}
