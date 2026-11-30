//
//  PushService.swift
//  Inly · Пуш-уведомления
//
//  Что делает: пуш-уведомления Inly на iPhone — лист согласия (после онбординга или при первом запуске после
//  обновления; второй раз — через 3 дня после «Не сейчас»), системный запрос разрешения, регистрация в APNs и токен,
//  советы и новости включены по умолчанию («Не сейчас» и выключатель в Настройках — отказ; версия принятого текста),
//  профиль устройства на сервер (при изменениях и раз в сутки), касание пуша: счёт открытий и переход в нужное место.
//  Зачем: владелец 26.09 — «пуш и на него согласие», маркетинговая цепочка от дня установки на системном языке и
//  рассылки по сегментам с сервера (ADR-0018); владелец 26.09 вечером — «по умолчанию включено». Guideline 4.5.4:
//  текст согласия на листе и в Настройках, отказ — в приложении; без разрешения iOS приложение работает как прежде.
//  Связи: AppContainer (создаёт, `start` при запуске), AppDelegate (токен через NotificationCenter), PushSystem,
//  PushBackend, PushProfile, PushTap, PushLink, AppNavigation (`onLink`), PushConsentScreen, Настройки,
//  StorageKeys; PushServiceTests.
//

import Foundation
import Observation

/// Пуш-уведомления.
@MainActor
@Observable
final class PushService {
    /// Версия текста согласия на советы и новости (поднимать при существенной правке текста листа).
    static let consentVersion = 1
    /// Через сколько после первого «Не сейчас» лист показывается второй (и последний) раз.
    static let secondPromptDelay: TimeInterval = 3 * 86_400
    /// Раз в сколько профиль уходит на сервер без изменений (сервер видит, что устройство живо).
    static let resyncInterval: TimeInterval = 86_400

    /// Разрешение iOS на уведомления.
    private(set) var permission: PermissionState = .notDetermined
    /// Советы и новости Inly: включены, пока пользователь не отказался («Не сейчас» на листе или выключатель в Настройках).
    private(set) var marketing: Bool
    /// Лист согласия на уведомления открыт.
    var present = false
    /// Переход по касанию пуша (ставит AppContainer).
    @ObservationIgnored var onLink: ((PushLink) -> Void)?
    /// Касание обычного пуша входящего звонка (без CallKit): id звонка — движку звонков (ставит AppContainer).
    @ObservationIgnored var onCall: ((String) -> Void)?
    /// Касание пуша «Новое сообщение» (2.0-B): id контакта, чей чат открыть (ставит AppContainer).
    @ObservationIgnored var onMessage: ((String) -> Void)?
    /// VoIP-токен, который можно отдать серверу сейчас (согласие v4 и CallKit включён; ставит AppContainer), фаза 5.
    @ObservationIgnored var voipToken: () -> String? = { nil }

    /// Хранилище согласия, счётчика показов и отпечатка профиля.
    @ObservationIgnored private let defaults: UserDefaults
    /// Сервер пушей (nil — не настоящий сервер: тесты, UI-тесты, превью).
    @ObservationIgnored private let backend: () -> (any PushBackend)?
    /// Системные вызовы.
    @ObservationIgnored private let system: PushSystem
    /// Подписки на токен APNs.
    @ObservationIgnored private var observers: [NSObjectProtocol] = []

    /// Сервис над хранилищем `defaults`, сервером `backend` и системными вызовами `system` (без побочных эффектов).
    init(defaults: UserDefaults = .standard, backend: @escaping () -> (any PushBackend)?,
         system: PushSystem) {
        self.defaults = defaults
        self.backend = backend
        self.system = system
        #if DEBUG
        // UI-тест первого запуска: лист уведомлений снова как у новой установки.
        if LaunchArgument.firstLaunch.isPresent {
            for key in [StorageKeys.Defaults.pushMarketing, StorageKeys.Defaults.pushConsentVersion, StorageKeys.Defaults.pushPromptCount,
                        StorageKeys.Defaults.pushFirstPromptAt, StorageKeys.Defaults.pushTipsAnswered] { defaults.removeObject(forKey: key) }
        }
        #endif
        // Нет значения — включены по умолчанию (владелец 26.09).
        marketing = (defaults.object(forKey: StorageKeys.Defaults.pushMarketing) as? Bool) ?? true
    }

    // MARK: - Запуск и состояние

    /// Запуск приложения: слушать токен APNs, узнать разрешение, при разрешении — зарегистрироваться в APNs, профиль.
    func start() {
        let center = NotificationCenter.default
        observers.append(center.addObserver(forName: .sovaPushToken, object: nil, queue: .main) { [weak self] note in
            guard let token = note.object as? Data else { return }
            Task { @MainActor in await self?.didReceive(token: token) }
        })
        observers.append(center.addObserver(forName: .sovaPushTokenFailed, object: nil, queue: .main) { note in
            // Без токена приложение работает как прежде; причина — в журнал (подпись без aps-environment, нет сети).
            let reason = (note.object as? Error)?.localizedDescription ?? "?"
            // Очередь .main, но SDK для iOS 18 не помечает замыкание главным актором (ADR-0026).
            MainActor.assumeIsolated {
                AppLog.shared.note(.talk, "пуши: токен не выдан — \(reason)")
            }
        })
        Task { await refresh() }
    }

    /// Возврат на экран (или запуск): разрешение могли поменять в Настройках iOS — перечитать, зарегистрироваться,
    /// отправить профиль, если он изменился или устарел.
    func refresh() async {
        permission = await system.permission()
        if permission.isUsable { system.registerForRemote() }
        await sync()
    }

    /// Ответил ли пользователь так, что лист больше не нужен: «Разрешить» на листе (согласие записано) или выключатель в Настройках.
    var hasAnsweredConsent: Bool {
        (defaults.object(forKey: StorageKeys.Defaults.pushMarketing) as? Bool) == true || defaults.bool(forKey: StorageKeys.Defaults.pushTipsAnswered)
    }

    /// Сколько раз показан лист согласия.
    var promptCount: Int { defaults.integer(forKey: StorageKeys.Defaults.pushPromptCount) }

    // MARK: - Лист согласия

    /// Онбординг закрыт: первый показ листа, если про уведомления ещё не спрашивали и iOS их не запретила.
    func offerAfterOnboarding() {
        guard promptCount == 0, !hasAnsweredConsent, permission != .denied else { return }
        showPrompt()
    }

    /// Возврат на экран: первый показ тем, у кого онбординг был раньше (обновление с 1.0 — «после онбординга» уже не
    /// наступит; `onboardingSeen`), второй и последний — через 3 дня после первого «Не сейчас»; не поверх другого листа
    /// и не во время разговора — `isBlocked`.
    func offerIfDue(isBlocked: Bool, onboardingSeen: Bool) {
        guard !isBlocked, !present, !hasAnsweredConsent, permission != .denied else { return }
        switch promptCount {
        case 0:
            guard onboardingSeen else { return }
            showPrompt()
        case 1:
            // Когда лист показан впервые.
            let first = defaults.double(forKey: StorageKeys.Defaults.pushFirstPromptAt)
            guard first > 0, system.now().timeIntervalSince1970 - first >= Self.secondPromptDelay else { return }
            showPrompt()
        default:
            return
        }
    }

    /// Показывает лист и считает показ.
    private func showPrompt() {
        let attempt = promptCount + 1
        defaults.set(attempt, forKey: StorageKeys.Defaults.pushPromptCount)
        if attempt == 1 { defaults.set(system.now().timeIntervalSince1970, forKey: StorageKeys.Defaults.pushFirstPromptAt) }
        present = true
        AppLog.shared.note(.talk, "пуши: лист согласия, показ \(attempt)")
    }

    /// «Разрешить»: согласие на советы и новости с версией текста, системный запрос (если iOS ещё не решила),
    /// регистрация в APNs, профиль на сервер.
    func accept() async {
        present = false
        setMarketing(true)
        // Разрешение сейчас (его могли дать раньше — на странице «Возможности» или в Настройках iOS).
        permission = await system.permission()
        if permission == .notDetermined || permission == .limited {
            _ = await system.requestPermission()
        }
        permission = await system.permission()
        if permission.isUsable { system.registerForRemote() }
        AppLog.shared.note(.talk, "пуши: согласие на советы и новости (версия \(Self.consentVersion)), iOS: \(permission == .granted ? "разрешено" : "не разрешено")")
        await sync(force: true)
    }

    /// «Не сейчас»: советы и новости выключены (отказ), лист закрывается; второй раз он появится не раньше чем через
    /// 3 дня. Возвращает задачу отправки профиля (тесты её ждут).
    @discardableResult
    func decline() -> Task<Void, Never> {
        present = false
        setMarketing(false)
        AppLog.shared.note(.talk, "пуши: «Не сейчас» (показ \(promptCount)) — советы и новости выключены")
        return Task { await sync(force: true) }
    }

    // MARK: - Настройки

    /// Выключатель «Советы и новости»: состояние меняется сразу (без мерцания выключателя) и считается окончательным
    /// ответом (лист больше не показывается), затем — системный запрос, если включили без разрешения iOS, и профиль
    /// на сервер. Возвращает задачу этого хвоста (тесты её ждут).
    @discardableResult
    func setTips(_ enabled: Bool) -> Task<Void, Never> {
        setMarketing(enabled)
        defaults.set(true, forKey: StorageKeys.Defaults.pushTipsAnswered)
        AppLog.shared.note(.talk, "пуши: советы и новости \(enabled ? "включены" : "выключены")")
        return Task {
            permission = await system.permission()
            if enabled, permission == .notDetermined || permission == .limited {
                _ = await system.requestPermission()
                permission = await system.permission()
                if permission.isUsable { system.registerForRemote() }
            }
            await sync(force: true)
        }
    }

    /// «Включить уведомления» в Настройках (iOS ещё не спрашивала): системный запрос; советы и новости остаются как
    /// есть (по умолчанию включены, выключатель рядом).
    func requestPermission() async {
        _ = await system.requestPermission()
        permission = await system.permission()
        if permission.isUsable { system.registerForRemote() }
        await sync(force: true)
    }

    /// Запоминает согласие (или отказ) и версию текста.
    private func setMarketing(_ enabled: Bool) {
        marketing = enabled
        defaults.set(enabled, forKey: StorageKeys.Defaults.pushMarketing)
        if enabled {
            defaults.set(Self.consentVersion, forKey: StorageKeys.Defaults.pushConsentVersion)
        } else {
            defaults.removeObject(forKey: StorageKeys.Defaults.pushConsentVersion)
        }
    }

    // MARK: - Токен и профиль

    /// iOS выдала токен APNs: запомнить и отправить профиль, если токен новый.
    func didReceive(token: Data) async {
        // Токен в hex.
        let hex = PushProfile.hex(token)
        let changed = defaults.string(forKey: StorageKeys.Defaults.pushToken) != hex
        defaults.set(hex, forKey: StorageKeys.Defaults.pushToken)
        if changed { AppLog.shared.note(.talk, "пуши: токен APNs получен (\(PushEnvironment.current().rawValue))") }
        await sync(force: changed)
    }

    /// Профиль устройства сейчас.
    var profile: PushProfile {
        // Версия согласия, если соглашался.
        let version = defaults.object(forKey: StorageKeys.Defaults.pushConsentVersion) as? Int
        return PushProfile(token: defaults.string(forKey: StorageKeys.Defaults.pushToken), environment: PushEnvironment.current(),
                           authorized: permission.isUsable, marketing: marketing, consentVersion: marketing ? version : nil,
                           languages: system.languages(), region: system.region(), timeZone: system.timeZone(), app: LogReporter.appInfo,
                           voipToken: voipToken())
    }

    /// Отправляет профиль на сервер, если он изменился, устарел (сутки) или `force`; ошибка сети — попытка в следующий раз.
    func sync(force: Bool = false) async {
        guard let backend = backend() else { return }
        // Разрешение — свежее: токен VoIP приходит при запуске раньше `refresh()`, и профиль уходил с «не спрашивали»
        // при разрешённых уведомлениях (ERR-0204, 12.10).
        permission = await system.permission()
        // Профиль и его отпечаток.
        let current = profile
        let now = system.now().timeIntervalSince1970
        let fresh = now - defaults.double(forKey: StorageKeys.Defaults.pushSyncedAt) < Self.resyncInterval
        guard force || current.fingerprint != defaults.string(forKey: StorageKeys.Defaults.pushSyncedFingerprint) || !fresh else { return }
        do {
            try await backend.registerPush(current.body)
            defaults.set(current.fingerprint, forKey: StorageKeys.Defaults.pushSyncedFingerprint)
            defaults.set(now, forKey: StorageKeys.Defaults.pushSyncedAt)
        } catch {
            AppLog.shared.note(.talk, "пуши: профиль не ушёл на сервер — \(error.localizedDescription)")
        }
    }

    // MARK: - Касание

    /// Касание пуша сервера: открытие — на сервер, переход — по `link`.
    func handleTap(_ userInfo: [AnyHashable: Any]) {
        guard let tap = PushTap.parse(userInfo) else { return }
        AppLog.shared.note(.talk, "пуши: касание \(tap.campaign ?? "?") → \(tap.link?.rawValue ?? "приложение")")
        if let sendID = tap.sendID, let backend = backend() {
            Task { try? await backend.pushOpened(sendID: sendID) }
        }
        if let callID = tap.callID {
            onCall?(callID)
        } else if let contactID = tap.contactID {
            onMessage?(contactID)
        } else if let link = tap.link {
            onLink?(link)
        }
    }
}
