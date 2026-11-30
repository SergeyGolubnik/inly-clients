//
//  SettingsViewModel.swift
//  Inly · Настройки
//
//  Что делает: состояние листа «Настройки» — удаление данных на сервере (`DeleteState`), правила
//  доступности кнопок; в DEBUG — разблокировка разделов разработчика и черновик токена владельца.
//  Зачем: MVVM (ADR-0009) — во вью ни сети, ни правил, ни форматирования; удаление данных раньше создавало клиент
//  сервера прямо во вью. Владелец, 19.09: пользователю — ничего о сервере, ключах и режимах.
//  Inly без ИИ (ADR-025): разделов «Баланс», «Ассистент» и «Память» нет — их экраны убраны.
//  Связи: AppSettings, DeviceDataErasing (BackendDeviceDataEraser),
//  CallAudioActivity.isRunning, AppLinks, SettingsScreen, SettingsViewModelTests.
//

import Foundation
import Observation

/// Состояние и команды листа «Настройки».
@MainActor
@Observable
final class SettingsViewModel {
    /// Состояние удаления данных устройства на сервере.
    enum DeleteState: Equatable {
        /// Ещё не удаляли.
        case idle
        /// Запрос отправлен.
        case deleting
        /// Сервер забыл устройство.
        case done
        /// Не удалось; `message` — текст ошибки.
        case failed(message: String)
    }

    /// Сколько касаний заголовка «Конфиденциальность» открывает разделы разработчика (DEBUG, владелец, 19.09).
    static let developerUnlockTapCount = 7

    /// Состояние удаления данных (подпись кнопки — `DeleteState+Display`).
    private(set) var deleteState: DeleteState = .idle
    /// Показан диалог подтверждения удаления.
    var isDeleteConfirmationPresented = false
    /// Показан лист инструкции (онбординг).
    var isGuidePresented = false
    /// Разделы разработчика открыты (только DEBUG; в релизе всегда `false`).
    private(set) var isDeveloperUnlocked = SettingsViewModel.developerByLaunchArgument
    /// Черновик токена владельца (DEBUG): в Keychain — по «Готово» на клавиатуре или уходу с поля, не на каждый
    /// символ (ERR-0014).
    var appTokenDraft = ""

    /// Настройки приложения.
    let settings: AppSettings
    /// Удаление данных устройства на сервере.
    private let dataEraser: any DeviceDataErasing
    /// Идёт ли где-то разговор или перевод (удалять данные во время сессии нельзя).
    private let isAudioRunning: @MainActor () -> Bool
    /// Пуш-уведомления (nil — тесты без них; 26.09).
    let push: PushService?
    /// Журнал приложения.
    private let log = AppLog.shared

    /// Ссылка «Оценить в App Store» (владелец, 19.09: рядом с карточкой оценки StoreKit).
    let reviewURL = AppLinks.writeReview
    /// Ссылка на политику конфиденциальности.
    let privacyURL = AppLinks.privacy

    /// Модель поверх сервисов; без побочных эффектов — загрузка в `.task` экрана.
    init(settings: AppSettings,
         dataEraser: any DeviceDataErasing = BackendDeviceDataEraser(),
         isAudioRunning: @escaping @MainActor () -> Bool = { CallAudioActivity.isRunning },
         push: PushService? = nil) {
        self.push = push
        self.settings = settings
        self.dataEraser = dataEraser
        self.isAudioRunning = isAudioRunning
    }

    /// Модель из контейнера зависимостей приложения.
    convenience init(container: AppContainer) {
        self.init(settings: container.settings, push: container.push)
    }

    // MARK: - Видимость разделов

    /// Раздел «Мои данные»: адрес сервера задан.
    var showsMyDataSection: Bool { settings.backendURL != nil }

    // MARK: - Подсказки

    /// «Как пользоваться приложением»: открыть инструкцию.
    func openGuide() {
        isGuidePresented = true
    }

    /// Инструкция пройдена или пропущена: закрыть лист.
    func closeGuide() {
        isGuidePresented = false
    }

    // MARK: - Тема

    /// Тема оформления: как в системе, светлая или тёмная (владелец 16.10).
    var appearance: AppAppearance {
        get { settings.appearance }
        set { settings.appearance = newValue }
    }

    // MARK: - Конфиденциальность

    /// Разделы разработчика открыты аргументом запуска `-developer` (только DEBUG; пульт не делает семь касаний).
    static var developerByLaunchArgument: Bool {
        #if DEBUG
        return LaunchArgument.developer.isPresent
        #else
        return false
        #endif
    }

    /// Семь касаний заголовка «Конфиденциальность»: открыть разделы разработчика (только DEBUG).
    func unlockDeveloper() {
        #if DEBUG
        isDeveloperUnlocked = true
        #endif
    }

    // MARK: - Мои данные

    /// Удалять можно: есть адрес сервера, это не владелец и нигде не идёт разговор или перевод.
    var canDeleteData: Bool {
        settings.backendURL != nil && !settings.hasOwnerToken && !isAudioRunning()
    }

    /// «Удалить мои данные»: показать подтверждение.
    func requestDeletion() {
        isDeleteConfirmationPresented = true
    }

    /// Подтверждено в диалоге: удаление в фоне, итог — на кнопке.
    func confirmDeletion() {
        Task { await deleteMyData() }
    }

    /// Просит сервер забыть устройство и запоминает итог.
    func deleteMyData() async {
        // Кривой адрес в настройках — удаление не начинается; иначе свой адрес разработчика или текущий адрес
        // подписанного конфига (C-0010).
        guard settings.backendURL != nil else { return }
        let url = settings.developerBackendURL ?? ServerDirectory.shared.activeURL
        deleteState = .deleting
        do {
            try await dataEraser.eraseDeviceData(at: url)
            deleteState = .done
            log.note(.talk, "backend: данные устройства удалены")
        } catch {
            deleteState = .failed(message: error.localizedDescription)
            log.note(.error, "backend: удаление данных: \(error.localizedDescription)")
        }
    }

    // MARK: - Секреты (DEBUG-поля)

    /// Черновики из настроек при открытии листа (ERR-0014).
    func loadSecretDrafts() {
        appTokenDraft = settings.appToken
    }

    /// Сохраняет черновики секретов в Keychain (одинаковые значения настройки не пишут повторно; ERR-0014).
    func commitSecrets() {
        settings.updateAppToken(appTokenDraft)
    }
}
