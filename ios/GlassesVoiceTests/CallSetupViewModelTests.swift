//
//  CallSetupViewModelTests.swift
//  Inly · Юнит-тесты: лист набора звонка
//
//  Что делает: проверяет лист набора — имя для ссылки, превью, цель `contact_id` и видеозвонок.
//  Зачем: В Inly нет перевода звонка и кошелька (ADR-025): лист без выбора языков, без «Переводить» и без листа «Баланс».
//  Связи: CallSetupViewModel, CallSetupTarget, CallEngine, FakeCallBackend, FakeCallAudio, FakeCallTransport, ContactsStore.
//

import XCTest
@testable import GlassesVoice

/// Тесты листа набора.
@MainActor
final class CallSetupViewModelTests: XCTestCase {
    /// Сервер звонков.
    private var backend: FakeCallBackend!
    /// Движок звонков на фейках.
    private var engine: CallEngine!
    /// Локальные данные.
    private var store: ContactsStore!
    /// Имя набора настроек.
    private let suite = "CallSetupViewModelTests"

    /// Свежие фейки.
    override func setUp() async throws {
        backend = FakeCallBackend()
        engine = CallEngine(backend: backend, audio: FakeCallAudio(), microphone: PreviewMicrophonePermission(granted: true),
                            makeSignal: { CallSignalClient(transport: FakeCallTransport(), delays: [0], grace: 30) })
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        store = ContactsStore(defaults: defaults)
        store.myLanguage = "ru"
    }

    /// Модель листа по ссылке.
    private func linkModel() -> CallSetupViewModel {
        CallSetupViewModel(target: .link, calls: engine, store: store)
    }

    /// Звонок по ссылке: имя и превью; языков в заявке нет.
    func testLinkCallRequest() async {
        store.displayName = "Сергей"
        let model = linkModel()
        model.showsNameInPreview = false
        await model.start()
        let request = try? XCTUnwrap(backend.requests.first)
        XCTAssertEqual(request?.target, .link(code: nil))
        XCTAssertEqual(request?.body.keys.sorted(), ["client_id", "kind", "label", "preview_name", "to"],
                       "языков звонка в теле запроса нет (ADR-025)")
        XCTAssertEqual(request?.label, "Сергей")
        XCTAssertEqual(request?.body["preview_name"] as? Bool, false)
        XCTAssertTrue(model.didStart)
    }

    /// Контакту — цель `contact_id`; имя в заголовке.
    func testContactTarget() async {
        let model = CallSetupViewModel(target: .contact(id: "c1", name: "Анна"), calls: engine, store: store)
        XCTAssertEqual(model.title, L10n.Call.setupTitleContact("Анна"))
        XCTAssertFalse(model.asksName, "the name is asked only for link calls")
        await model.start()
        XCTAssertEqual(backend.requests.first?.target, .contact(id: "c1"))
        XCTAssertNil(backend.requests.first?.body["preview_name"])
    }

    /// Видеозвонок — `kind: video`; имя в превью по умолчанию включено.
    func testVideoCallStarts() async {
        let model = CallSetupViewModel(target: .contact(id: "c1", name: "Анна", video: true), calls: engine, store: store)
        XCTAssertTrue(model.isVideo)
        await model.start()
        let request = backend.requests.first
        XCTAssertEqual(request?.body["kind"] as? String, "video")
        XCTAssertEqual(request?.previewName, true)
    }
}
