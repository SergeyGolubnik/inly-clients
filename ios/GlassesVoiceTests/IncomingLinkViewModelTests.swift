//
//  IncomingLinkViewModelTests.swift
//  Inly · Тесты «Общения»
//
//  Что делает: лист ссылки, открытой снаружи, — просроченное и уже погашенное приглашение даёт понятный текст,
//  контакт не появляется и ничего не гасится; живое приглашение показывается и гасится одним касанием.
//  Зачем: H-0043 — сценарий F03 С5 («срок истёк»): iOS не имел теста на отказ ссылки, чат не должен создаваться.
//  Связи: IncomingLinkViewModel, CommunicationService, LinkInfo, FakeCommunicationBackend, CallEngine (фейки).
//

import XCTest
@testable import GlassesVoice

/// Тесты листа ссылки, открытой снаружи.
@MainActor
final class IncomingLinkViewModelTests: XCTestCase {
    /// Код ссылки.
    private let code = "7K2M9QXA"
    /// Сервер «Общения».
    private var backend: FakeCommunicationBackend!
    /// Сервис «Общения».
    private var service: CommunicationService!
    /// Движок звонков (ссылке-звонку нужен ответ).
    private var engine: CallEngine!
    /// Имя набора настроек.
    private let suite = "IncomingLinkViewModelTests"

    /// Свежие фейки.
    override func setUp() async throws {
        backend = FakeCommunicationBackend()
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        service = CommunicationService(backend: backend, store: ContactsStore(defaults: defaults))
        engine = CallEngine(backend: FakeCallBackend(), audio: FakeCallAudio(), microphone: PreviewMicrophonePermission(granted: true),
                            makeSignal: { CallSignalClient(transport: FakeCallTransport(), delays: [0], grace: 30) })
    }

    /// Модель листа по коду.
    private func makeModel() -> IncomingLinkViewModel {
        IncomingLinkViewModel(code: code, service: service, calls: engine)
    }

    /// С5 · Срок истёк: «ссылка истекла», код не гасится, чат не создаётся (H-0043).
    func test_С5_ExpiredInviteCreatesNoChat() async {
        backend.failure = .linkExpired
        let model = makeModel()
        await model.load()
        XCTAssertEqual(model.stage, .failed(L10n.Invite.errorExpired))
        XCTAssertEqual(backend.calls, ["link \(code)"], "код только спросили — гасить нечего")
        XCTAssertTrue(service.contacts.isEmpty, "чат не создан")
        // «Добавить в контакты» в этом состоянии недоступно.
        await model.addContact()
        XCTAssertTrue(backend.calls.contains("link \(code)"))
        XCTAssertFalse(backend.calls.contains("redeem \(code)"), "погашения не было")
        XCTAssertTrue(service.contacts.isEmpty)
    }

    /// С5 · Ссылку уже погасили: тот же отказ, контакт не появляется второй раз (H-0043).
    func test_С5_RedeemedInviteIsRefusedToo() async {
        backend.linkInfo = LinkInfo(code: code, kind: .contact, state: "redeemed", fromLabel: "Anna")
        let model = makeModel()
        await model.load()
        XCTAssertEqual(model.stage, .failed(L10n.Invite.errorExpired))
        XCTAssertTrue(service.contacts.isEmpty)
    }

    /// Живое приглашение: имя пригласившего и погашение одним касанием (обратный случай, чтобы отказ не был «всегда»).
    func test_С5_OpenInviteIsRedeemed() async throws {
        backend.linkInfo = LinkInfo(code: code, kind: .contact, state: "open", fromLabel: "Anna")
        backend.redeemResult = (ContactRecord(id: "c9"), "Anna")
        let model = makeModel()
        await model.load()
        XCTAssertEqual(model.stage, .contact(backend.linkInfo!))
        XCTAssertEqual(model.title, L10n.Incoming.contactTitle("Anna"))
        await model.addContact()
        XCTAssertTrue(backend.calls.contains("redeem \(code)"))
        XCTAssertEqual(service.contacts.map(\.id), ["c9"])
        XCTAssertEqual(model.namePrompt?.id, "c9")
    }
}
