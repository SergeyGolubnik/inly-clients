//
//  RegistrationByLinkTests.swift
//  Inly · Тесты «Общения»
//
//  Что делает: регистрация по ссылке-приглашению — код, открытый до окончания онбординга, не теряется и не
//  показывается вторым листом поверх онбординга; после онбординга открывается лист, погашение добавляет пригласившего
//  в список чатов; лист согласия на уведомления не перебивает приглашение (ERR-0018).
//  Зачем: H-0043 — сценарий F02 С2 («регистрация по ссылке»): код гасится, пригласивший появляется в чатах.
//  Связи: CommunicationViewModel, CommunicationService, AppNavigation, FakeCommunicationBackend, CallEngine (фейки).
//

import XCTest
@testable import GlassesVoice

/// Регистрация по ссылке-приглашению.
@MainActor
final class RegistrationByLinkTests: XCTestCase {
    /// Код ссылки.
    private let code = "7K2M9QXA"
    /// Сервер «Общения».
    private var backend: FakeCommunicationBackend!
    /// Сервис «Общения».
    private var service: CommunicationService!
    /// Движок звонков.
    private var engine: CallEngine!
    /// Флаги сервера.
    private var features: ServerFeatures!
    /// Переходы приложения.
    private var navigation: AppNavigation!
    /// Модель вкладки «Общение».
    private var model: CommunicationViewModel!
    /// Имя набора настроек.
    private let suite = "RegistrationByLinkTests"

    /// Свежие фейки.
    override func setUp() async throws {
        backend = FakeCommunicationBackend()
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        service = CommunicationService(backend: backend, store: ContactsStore(defaults: defaults))
        engine = CallEngine(backend: FakeCallBackend(), audio: FakeCallAudio(), microphone: PreviewMicrophonePermission(granted: true),
                            makeSignal: { CallSignalClient(transport: FakeCallTransport(), delays: [0], grace: 30) })
        features = ServerFeatures(client: { nil })
        features.apply(BackendFeatures(json: ["features": ["calls": true, "messages": true, "attachments": true]]))
        navigation = AppNavigation()
        model = CommunicationViewModel(service: service, calls: engine, features: features, navigation: navigation)
    }

    /// С2 · Ссылка до конца онбординга ждёт его закрытия, потом гасится и пригласивший появляется в чатах (H-0043).
    func test_С2_InviteByLinkIsRedeemedAfterOnboarding() async throws {
        navigation.openLink(code: code)
        // Онбординг открыт: второй лист iOS не покажет (ERR-0018).
        model.onboardingShown = { true }
        model.takePendingLink()
        XCTAssertNil(model.sheet, "пока онбординг открыт, лист ссылки не показывается")
        XCTAssertEqual(navigation.pendingLinkCode, code, "код не потерян")
        // Онбординг закрыт — лист ссылки.
        model.onboardingShown = { false }
        model.takePendingLink()
        XCTAssertEqual(model.sheet, .incomingLink(code: code))
        // Погашение: пригласивший в списке чатов.
        backend.redeemResult = (ContactRecord(id: "c9"), "Mark")
        let result = try await service.redeem(code: code, via: .link)
        XCTAssertEqual(result.contact.id, "c9")
        XCTAssertEqual(result.fromLabel, "Mark")
        XCTAssertEqual(model.contactRows.map(\.id), ["c9"], "пригласивший появился в чатах")
        XCTAssertEqual(backend.calls.filter { $0 == "redeem \(code)" }.count, 1, "код погашен один раз")
    }

    /// С2 · Лист согласия на уведомления уступает приглашению, а не отменяет его (ERR-0018, H-0043).
    func test_С2_PushConsentDoesNotStealTheInvite() async {
        navigation.openLink(code: code)
        // Лист согласия открыт (или ждёт показа) — ссылка показывается после его анимации.
        model.deferPushConsent = { true }
        model.takePendingLink()
        let shown = await BackendStub.waitUntil { model.sheet != nil }
        XCTAssertTrue(shown, "приглашение важнее согласия")
        XCTAssertEqual(model.sheet, .incomingLink(code: code))
    }
}
