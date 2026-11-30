//
//  CallAudioRouteCatalogTests.swift
//  Inly · Тесты звонков
//
//  Что делает: меню «Звук» звонка и выбор звука при старте на реальных именах устройств из журналов владельца:
//  очки «RB Meta 00BH» первыми, «AirPods3 (Сергей)» — AirPods, часы «HUAWEI WATCH Ultimate-285» не попадают, проводные —
//  «Наушники», машина; «Телефон» только при разговорном динамике (iPad без него); гарнитура при старте важнее
//  «у уха» / «Динамика»; имена сравниваются по словам, а не по подстроке (ERR-0038).
//  Зачем: план «Общение», фаза 5 (владелец 12.10, «как в WhatsApp»).
//  Связи: CallAudioRouteCatalog, AudioRouting (`looksLikeGlasses`, `isIgnoredAccessory`, `matches`).
//

import AVFoundation
import XCTest
@testable import GlassesVoice

/// Тесты меню «Звук».
final class CallAudioRouteCatalogTests: XCTestCase {
    /// Встроенный микрофон.
    private let mic = AudioPortSnapshot(type: .builtInMic, name: "iPhone Microphone", uid: "mic")
    /// Очки Meta (имя из журнала сборки 18).
    private let glasses = AudioPortSnapshot(type: .bluetoothHFP, name: "RB Meta 00BH", uid: "glasses")
    /// AirPods владельца.
    private let airpods = AudioPortSnapshot(type: .bluetoothHFP, name: "AirPods3 (Сергей)", uid: "airpods")
    /// Часы HUAWEI (владелец 18.09: звук уходил им).
    private let watch = AudioPortSnapshot(type: .bluetoothHFP, name: "HUAWEI WATCH Ultimate-285", uid: "watch")
    /// Проводная гарнитура.
    private let wired = AudioPortSnapshot(type: .headsetMic, name: "Headset Microphone", uid: "wired")
    /// Машина.
    private let car = AudioPortSnapshot(type: .carAudio, name: "BMW 12345", uid: "car")

    /// Меню: «Телефон», «Динамик», затем гарнитуры (очки первыми), без часов и встроенного микрофона, без повторов.
    func testOptionsListPhoneSpeakerThenHeadsetsGlassesFirstWithoutWatches() {
        let options = CallAudioRouteCatalog.options(inputs: [mic, airpods, watch, glasses, wired, car, airpods], hasReceiver: true)
        XCTAssertEqual(options.map(\.route), [.receiver, .speaker, .port(uid: "glasses"), .port(uid: "airpods"), .port(uid: "wired"),
                                               .port(uid: "car")])
        XCTAssertEqual(options.map(\.kind), [.receiver, .speaker, .glasses, .airPods, .wired, .car])
        XCTAssertEqual(options[2].deviceName, "RB Meta 00BH")
    }

    /// iPad без разговорного динамика: «Телефона» нет.
    func testNoPhoneOptionWithoutReceiver() {
        XCTAssertEqual(CallAudioRouteCatalog.options(inputs: [mic], hasReceiver: false).map(\.route), [.speaker])
    }

    /// Маршрут сейчас: гарнитура на входе → она; иначе громкий динамик → «Динамик»; иначе «Телефон».
    func testCurrentRouteFollowsTheSession() {
        let speaker = AudioPortSnapshot(type: .builtInSpeaker, name: "Speaker", uid: "spk")
        let receiver = AudioPortSnapshot(type: .builtInReceiver, name: "Receiver", uid: "rcv")
        XCTAssertEqual(CallAudioRouteCatalog.current(inputs: [airpods], outputs: [airpods]), .port(uid: "airpods"))
        XCTAssertEqual(CallAudioRouteCatalog.current(inputs: [mic], outputs: [speaker]), .speaker)
        XCTAssertEqual(CallAudioRouteCatalog.current(inputs: [mic], outputs: [receiver]), .receiver)
        XCTAssertEqual(CallAudioRouteCatalog.current(inputs: [watch], outputs: [receiver]), .receiver, "часы — не гарнитура")
    }

    /// Старт: очки → другая HFP-гарнитура → проводная; без гарнитур — «у уха» или «Динамик» по настройке; часы — нет.
    func testAutomaticRoutePrefersHeadsetsThenTheSetting() {
        XCTAssertEqual(CallAudioRouteCatalog.automatic(inputs: [mic, airpods, glasses], startsOnSpeaker: false, hasReceiver: true), .port(uid: "glasses"))
        XCTAssertEqual(CallAudioRouteCatalog.automatic(inputs: [mic, wired, airpods], startsOnSpeaker: false, hasReceiver: true), .port(uid: "airpods"))
        XCTAssertEqual(CallAudioRouteCatalog.automatic(inputs: [mic, wired], startsOnSpeaker: true, hasReceiver: true), .port(uid: "wired"))
        XCTAssertEqual(CallAudioRouteCatalog.automatic(inputs: [mic, watch], startsOnSpeaker: false, hasReceiver: true), .receiver)
        XCTAssertEqual(CallAudioRouteCatalog.automatic(inputs: [mic], startsOnSpeaker: true, hasReceiver: true), .speaker)
        XCTAssertEqual(CallAudioRouteCatalog.automatic(inputs: [mic], startsOnSpeaker: false, hasReceiver: false), .speaker, "iPad")
    }

    /// ERR-0038: слова, а не подстрока — «Metallica Buds» не очки, «Bandit Pro» и «Watchman» — не часы; номер модели
    /// после маркера («Galaxy Watch7», «Galaxy Fit2») — часы и браслет.
    func testAccessoryNamesAreMatchedByWords() {
        XCTAssertFalse(AudioRouting.looksLikeGlasses(name: "Metallica Buds"))
        XCTAssertTrue(AudioRouting.looksLikeGlasses(name: "Ray-Ban Meta Gen 2"))
        XCTAssertTrue(AudioRouting.looksLikeGlasses(name: "Oakley Meta HSTN"))
        XCTAssertFalse(AudioRouting.isIgnoredAccessory(name: "Bandit Pro"))
        XCTAssertFalse(AudioRouting.isIgnoredAccessory(name: "Watchman Headset"))
        XCTAssertTrue(AudioRouting.isIgnoredAccessory(name: "Galaxy Watch7"))
        XCTAssertTrue(AudioRouting.isIgnoredAccessory(name: "Galaxy Fit2"))
        XCTAssertTrue(AudioRouting.isIgnoredAccessory(name: "Mi Smart Band 8"))
        XCTAssertEqual(CallAudioRouteCatalog.kind(of: AudioPortSnapshot(type: .bluetoothHFP, name: "Metallica Buds", uid: "x")), .bluetooth)
    }
}
