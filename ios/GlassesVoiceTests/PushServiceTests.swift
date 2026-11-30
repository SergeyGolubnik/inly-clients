//
//  PushServiceTests.swift
//  Inly · Тесты
//
//  Что делает: проверяет пуш-уведомления на iPhone без iOS и сервера — советы и новости по умолчанию включены, лист
//  согласия (после онбординга или при первом запуске после обновления, второй раз
//  через 3 дня, не при запрете iOS и не после ответа), «Разрешить» (согласие с версией, системный запрос, APNs,
//  профиль), выключатель «Советы и новости», токен и отправку профиля (только при изменении или раз в сутки),
//  касание пуша (открытие на сервер, переход), окружение APNs по профилю подписи, переходы по ссылкам.
//  Зачем: владелец 26.09 — пуши с согласием, цепочка по дням установки и рассылки по сегментам (ADR-0018).
//  Связи: PushService, PushSystem, PushProfile, PushTap, PushEnvironment, AppNavigation, FakePushBackend.
//

import XCTest
@testable import GlassesVoice

/// Пуш-уведомления на iPhone.
@MainActor
final class PushServiceTests: XCTestCase {
    /// Хранилище теста.
    private var defaults: UserDefaults!
    /// Разрешение iOS в фейке.
    private var permission: PermissionState = .notDetermined
    /// Что ответит системный запрос.
    private var grants = true
    /// Сколько раз спрашивали iOS.
    private var requests = 0
    /// Сколько раз регистрировались в APNs.
    private var registrations = 0
    /// Часы фейка.
    private var now = Date(timeIntervalSince1970: 1_800_000_000)
    /// Регион фейка.
    private var region = "SI"

    /// Чистое хранилище и фейки iOS.
    override func setUp() {
        super.setUp()
        defaults = UserDefaults(suiteName: "push-tests")
        defaults.removePersistentDomain(forName: "push-tests")
        permission = .notDetermined
        grants = true
        requests = 0
        registrations = 0
        region = "SI"
    }

    /// Сервис над фейками.
    private func makeService(backend: FakePushBackend?) -> PushService {
        let system = PushSystem(
            permission: { [unowned self] in permission },
            requestPermission: { [unowned self] in
                requests += 1
                permission = grants ? .granted : .denied
                return grants
            },
            registerForRemote: { [unowned self] in registrations += 1 },
            languages: { ["ru-RU", "en-US", "sl-SI"] },
            region: { [unowned self] in region },
            timeZone: { "Europe/Ljubljana" },
            now: { [unowned self] in now })
        return PushService(defaults: defaults, backend: { backend }, system: system)
    }

    /// Лист: после онбординга один раз; «Не сейчас» — второй показ не раньше чем через 3 дня и последний.
    func testPromptAfterOnboardingThenOnceMoreAfterThreeDays() {
        let push = makeService(backend: nil)
        push.offerAfterOnboarding()
        XCTAssertTrue(push.present)
        XCTAssertEqual(push.promptCount, 1)
        push.decline()
        XCTAssertFalse(push.present)
        XCTAssertFalse(push.marketing, "«Not now» turns tips and news off")
        push.offerAfterOnboarding()
        XCTAssertFalse(push.present, "the first prompt is shown once")
        now += 86_400
        push.offerIfDue(isBlocked: false, onboardingSeen: true)
        XCTAssertFalse(push.present, "a day later is too early")
        now += 2 * 86_400
        push.offerIfDue(isBlocked: true, onboardingSeen: true)
        XCTAssertFalse(push.present, "not over another sheet or a conversation")
        push.offerIfDue(isBlocked: false, onboardingSeen: true)
        XCTAssertTrue(push.present, "three days after «Not now»")
        push.decline()
        now += 30 * 86_400
        push.offerIfDue(isBlocked: false, onboardingSeen: true)
        XCTAssertFalse(push.present, "never a third time")
        XCTAssertEqual(push.promptCount, 2)
        XCTAssertFalse(push.hasAnsweredConsent)
    }

    /// Лист не показывается, если iOS уже запретила уведомления или пользователь уже ответил выключателем.
    func testNoPromptWhenDeniedOrAnswered() async {
        permission = .denied
        let denied = makeService(backend: nil)
        await denied.refresh()
        denied.offerAfterOnboarding()
        XCTAssertFalse(denied.present)
        permission = .granted
        let answered = makeService(backend: nil)
        await answered.setTips(false).value
        answered.offerAfterOnboarding()
        XCTAssertFalse(answered.present, "the user already answered in Settings")
    }

    /// Советы и новости включены по умолчанию (владелец 26.09): без ответа профиль уходит с согласием, но без версии
    /// текста; «Включить уведомления» в Настройках их не сбрасывает.
    func testTipsAreOnByDefault() async throws {
        permission = .granted
        let backend = FakePushBackend()
        let push = makeService(backend: backend)
        XCTAssertTrue(push.marketing)
        XCTAssertFalse(push.hasAnsweredConsent)
        await push.refresh()
        var body = try XCTUnwrap(backend.profiles.last)
        XCTAssertEqual(body["marketing"] as? Bool, true)
        XCTAssertNil(body["consent_version"], "on by default is not a signed consent text")
        permission = .notDetermined
        let fresh = makeService(backend: backend)
        await fresh.requestPermission()
        // Регистраций в APNs две: первый сервис при `refresh` (разрешение уже было) и второй после системного запроса.
        XCTAssertEqual([requests, registrations], [1, 2])
        body = try XCTUnwrap(backend.profiles.last)
        XCTAssertEqual([body["marketing"] as? Bool, body["authorized"] as? Bool], [true, true])
    }

    /// «Не сейчас» выключает советы и новости и уходит на сервер; выключатель в Настройках включает их обратно и
    /// закрывает вопрос листа.
    func testNotNowTurnsTipsOffUntilTheSwitch() async throws {
        permission = .granted
        let backend = FakePushBackend()
        let push = makeService(backend: backend)
        push.offerAfterOnboarding()
        await push.decline().value
        XCTAssertFalse(push.marketing)
        XCTAssertEqual(try XCTUnwrap(backend.profiles.last)["marketing"] as? Bool, false)
        XCTAssertFalse(push.hasAnsweredConsent, "the sheet may come once more")
        await push.setTips(true).value
        XCTAssertTrue(push.marketing)
        XCTAssertTrue(push.hasAnsweredConsent, "the switch is a final answer")
        XCTAssertEqual(try XCTUnwrap(backend.profiles.last)["consent_version"] as? Int, PushService.consentVersion)
    }

    /// Обновление с 1.0: онбординг был раньше — лист при первом запуске (не поверх другого листа), один раз.
    func testPromptOnFirstLaunchAfterUpgrade() {
        let push = makeService(backend: nil)
        push.offerIfDue(isBlocked: false, onboardingSeen: false)
        XCTAssertFalse(push.present, "a new install gets the sheet after the onboarding")
        push.offerIfDue(isBlocked: true, onboardingSeen: true)
        XCTAssertFalse(push.present)
        push.offerIfDue(isBlocked: false, onboardingSeen: true)
        XCTAssertTrue(push.present)
        XCTAssertEqual(push.promptCount, 1)
        push.present = false
        push.offerIfDue(isBlocked: false, onboardingSeen: true)
        XCTAssertFalse(push.present, "once")
    }

    /// «Разрешить»: согласие с версией текста, системный запрос, регистрация в APNs, профиль на сервер.
    func testAllowRequestsPermissionAndSendsTheProfile() async throws {
        let backend = FakePushBackend()
        let push = makeService(backend: backend)
        push.offerAfterOnboarding()
        await push.accept()
        XCTAssertFalse(push.present)
        XCTAssertEqual([requests, registrations], [1, 1])
        XCTAssertEqual(push.permission, .granted)
        XCTAssertTrue(push.marketing)
        let body = try XCTUnwrap(backend.profiles.last)
        XCTAssertEqual(body["marketing"] as? Bool, true)
        XCTAssertEqual(body["authorized"] as? Bool, true)
        XCTAssertEqual(body["consent_version"] as? Int, PushService.consentVersion)
        XCTAssertEqual(body["language"] as? String, "ru-RU", "the system language first")
        XCTAssertEqual(body["languages"] as? [String], ["ru-RU", "en-US", "sl-SI"])
        XCTAssertEqual(body["region"] as? String, "SI")
        XCTAssertEqual(body["timezone"] as? String, "Europe/Ljubljana")
        XCTAssertEqual(body["platform"] as? String, "ios", "C-0011: platform explicit, parity with Android")
        XCTAssertEqual(body["environment"] as? String, "sandbox", "the simulator is the APNs sandbox")
        XCTAssertNil(body["token"], "no token before iOS gives one")
        XCTAssertNotNil((body["app"] as? [String: String])?["version"])
    }

    /// iOS отказала на системный запрос: согласие на советы записано, но профиль говорит «показ запрещён».
    func testAllowButIOSRefuses() async throws {
        grants = false
        let backend = FakePushBackend()
        let push = makeService(backend: backend)
        await push.accept()
        XCTAssertEqual(registrations, 0)
        XCTAssertEqual(try XCTUnwrap(backend.profiles.last)["authorized"] as? Bool, false)
    }

    /// VoIP-токен (фаза 5): без согласия v4 / CallKit — `null` (сервер забывает прежний); можно — уходит токен и профиль
    /// отправляется заново.
    func testVoIPTokenIsSentOnlyWhenAllowed() async throws {
        permission = .granted
        let backend = FakePushBackend()
        let push = makeService(backend: backend)
        // VoIP-токен, который разрешено отдать.
        var allowed: String?
        push.voipToken = { allowed }
        await push.refresh()
        XCTAssertTrue(try XCTUnwrap(backend.profiles.last)["voip_token"] is NSNull)
        allowed = "c0ffee"
        await push.sync()
        XCTAssertEqual(try XCTUnwrap(backend.profiles.last)["voip_token"] as? String, "c0ffee")
        XCTAssertEqual(backend.profiles.count, 2)
    }

    /// Касание обычного пуша звонка (без CallKit): id звонка — движку звонков, а не переход по ссылке.
    func testCallPushTapGoesToTheCallEngine() {
        let push = makeService(backend: nil)
        // Что получил движок звонков и навигация.
        var calls: [String] = [], links: [PushLink] = []
        push.onCall = { calls.append($0) }
        push.onLink = { links.append($0) }
        push.handleTap(["inly": ["link": "communication", "kind": "call", "call_id": "AAAAAAAA-BBBB-4CCC-8DDD-EEEEEEEEEEEE"]])
        push.handleTap(["inly": ["link": "communication", "kind": "call", "call_id": "not-a-uuid"]])
        XCTAssertEqual(calls, ["aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"])
        XCTAssertEqual(links, [.communication])
    }

    /// Токен и профиль: новый токен уходит сразу; тот же профиль — не чаще раза в сутки; изменение — сразу; сбой сети —
    /// повтор в следующий раз.
    func testProfileIsSentOnChangeOrDaily() async throws {
        permission = .granted
        let backend = FakePushBackend()
        let push = makeService(backend: backend)
        await push.refresh()
        XCTAssertEqual(backend.profiles.count, 1)
        await push.didReceive(token: Data([0xAB, 0x01, 0xFF]))
        XCTAssertEqual(backend.profiles.last?["token"] as? String, "ab01ff")
        XCTAssertEqual(backend.profiles.count, 2)
        await push.didReceive(token: Data([0xAB, 0x01, 0xFF]))
        await push.refresh()
        XCTAssertEqual(backend.profiles.count, 2, "nothing changed")
        region = "DE"
        await push.refresh()
        XCTAssertEqual(backend.profiles.count, 3, "the region changed")
        now += 25 * 3_600
        await push.refresh()
        XCTAssertEqual(backend.profiles.count, 4, "once a day anyway")
        backend.fails = true
        region = "RU"
        await push.refresh()
        backend.fails = false
        await push.refresh()
        XCTAssertEqual(backend.profiles.last?["region"] as? String, "RU", "a failed send is retried")
    }

    /// Выключатель «Советы и новости»: выключение уходит на сервер сразу, версия согласия стирается.
    func testTipsOffIsSentAtOnce() async throws {
        permission = .granted
        let backend = FakePushBackend()
        let push = makeService(backend: backend)
        await push.accept()
        await push.setTips(false).value
        XCTAssertFalse(push.marketing)
        let body = try XCTUnwrap(backend.profiles.last)
        XCTAssertEqual(body["marketing"] as? Bool, false)
        XCTAssertNil(body["consent_version"])
        XCTAssertEqual(requests, 0, "iOS already allowed notifications")
    }

    /// Касание пуша сервера: открытие — на сервер (id только UUID), переход — по ссылке; чужие уведомления — мимо.
    func testTapCountsTheOpenAndFollowsTheLink() async throws {
        let backend = FakePushBackend()
        let push = makeService(backend: backend)
        var links: [PushLink] = []
        push.onLink = { links.append($0) }
        let id = "3F2504E0-4F89-11D3-9A0C-0305E82C3301"
        push.handleTap(["aps": ["alert": ["title": "t"]], "inly": ["send": id, "link": "translator", "campaign": "b:1a2b3c4d"]])
        push.handleTap(["inly": ["send": "../../admin", "link": "nowhere"]])
        push.handleTap(["action": "x"])
        try await Task.sleep(nanoseconds: 50_000_000)
        XCTAssertEqual(backend.opened, [id.lowercased()])
        XCTAssertEqual(links, [.translator])
        XCTAssertEqual(PushTap.parse(["inly": ["campaign": "b:1a2b3c4d"]]), PushTap(sendID: nil, campaign: "b:1a2b3c4d", link: nil))
    }

    /// Окружение APNs по профилю подписи: development — песочница, иначе и без ключа — боевое.
    func testEnvironmentFromTheProvisioningProfile() {
        let development = Data("junk<plist><dict><key>aps-environment</key>\n\t<string>development</string></dict></plist>junk".utf8)
        let production = Data("<key>aps-environment</key><string>production</string>".utf8)
        XCTAssertEqual(PushEnvironment.parse(provision: development), .sandbox)
        XCTAssertEqual(PushEnvironment.parse(provision: production), .production)
        XCTAssertEqual(PushEnvironment.parse(provision: Data([0x30, 0x82, 0xFF])), .production)
        XCTAssertEqual(PushProfile.hex(Data([0x00, 0x0F, 0xA0])), "000fa0")
    }

    /// Ссылки событий App Store `inly://<место>` (07.10): своя схема и известное место — переход, остальное — нет.
    func testAppURLsMapToPushLinks() throws {
        XCTAssertEqual(PushLink(url: try XCTUnwrap(URL(string: "inly://translator"))), .translator)
        XCTAssertEqual(PushLink(url: try XCTUnwrap(URL(string: "INLY://Conversation"))), .conversation)
        XCTAssertNil(PushLink(url: try XCTUnwrap(URL(string: "inly://unknown"))))
        XCTAssertNil(PushLink(url: try XCTUnwrap(URL(string: "glassesvoice://translator"))))
        XCTAssertNil(PushLink(url: try XCTUnwrap(URL(string: "https://inly.chat/translator"))))
    }

    /// Переходы по ссылкам пуша: снятые экраны (переводчик, «Помощник», «Баланс») открывают «Общение», «Настройки» — вкладку.
    func testNavigationFollowsPushLinks() {
        let navigation = AppNavigation()
        navigation.open(.translator)
        XCTAssertEqual(navigation.tab, .communication)
        navigation.open(.balance)
        XCTAssertEqual(navigation.tab, .communication)
        navigation.open(.conversation)
        XCTAssertEqual(navigation.tab, .communication)
        navigation.open(.capabilities)
        XCTAssertEqual(navigation.tab, .settings)
        navigation.open(.memory)
        XCTAssertEqual(navigation.tab, .settings)
        navigation.open(.settings)
        XCTAssertEqual(navigation.tab, .settings)
    }
}
