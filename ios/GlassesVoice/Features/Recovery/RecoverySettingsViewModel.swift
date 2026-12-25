//
//  RecoverySettingsViewModel.swift
//  Inly · Резервная фраза · Настройки
//
//  Что делает: раздел «Резервная фраза» в Настройках — состояние на сервере («Не создана» / «Создана <дата>»),
//  открытие потока создания, выключение с подтверждением и тексты отказов.
//  Зачем: C-0050, ADR-069 — 12 слов возвращают учётную запись на новом телефоне; выключить фразу можно, зная, чем
//  рискует человек.
//  Связи: RecoveryProviding, RecoveryCreateViewModel, SettingsRecoverySection, SettingsScreen;
//  RecoveryViewModelTests. Аналог на Android — RecoverySettingsViewModel.kt.
//

import Foundation
import Observation

/// Состояние и команды раздела «Резервная фраза».
@MainActor
@Observable
final class RecoverySettingsViewModel {
    /// Состояние фразы на сервере; nil — ещё не загружено.
    private(set) var status: RecoveryStatus?
    /// Идёт загрузка состояния.
    private(set) var isLoading = false
    /// Ошибка загрузки или выключения; nil — нет.
    private(set) var errorText: String?
    /// Открыт поток создания фразы на весь экран.
    private(set) var isCreating = false
    /// Поток создания: слова живут здесь и стираются при уходе.
    private(set) var create: RecoveryCreateViewModel
    /// Показано подтверждение «Выключить».
    var isDisableConfirmationPresented = false

    /// Откуда брать состояние и куда писать фразу.
    @ObservationIgnored private let provider: RecoveryProviding

    /// Модель над сервисом резервной фразы.
    init(provider: RecoveryProviding) {
        self.provider = provider
        create = RecoveryCreateViewModel(provider: provider)
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer) {
        self.init(provider: container.recovery)
    }

    /// Фраза создана.
    var isEnabled: Bool { status?.enabled == true }

    /// Состояние раздела: «Не создана» или «Создана <дата>»; пусто, пока не загружено.
    var statusText: String {
        guard let status else { return "" }
        guard status.enabled else { return L10n.Recovery.settingsStatusNone }
        guard let date = status.createdAt else { return L10n.Recovery.settingsStatusNone }
        return L10n.Recovery.settingsStatusCreated(date.formatted(date: .abbreviated, time: .omitted))
    }

    /// Пояснение раздела: включён ли автоматический возврат и зачем нужна фраза.
    var footer: String {
        guard let status else { return L10n.Recovery.settingsFooter }
        return (status.autoCreatedAt == nil ? L10n.Recovery.autoOff : L10n.Recovery.autoOn) + "\n\n" + L10n.Recovery.settingsFooter
    }

    /// Загрузить состояние фразы с сервера (появление раздела).
    func load() async {
        isLoading = true
        do {
            status = try await provider.status()
            errorText = nil
        } catch {
            errorText = L10n.Recovery.settingsFailed
        }
        isLoading = false
    }

    /// «Создать фразу» / «Создать новую»: открыть поток создания с новой фразой.
    func startCreate() {
        create.begin()
        isCreating = true
    }

    /// Поток создания закрыт: стереть слова и обновить состояние.
    func finishCreate() {
        isCreating = false
        create.reset()
        Task { await load() }
    }

    /// «Выключить» после подтверждения.
    func disable() async {
        do {
            try await provider.disable()
            errorText = nil
        } catch {
            errorText = L10n.Recovery.settingsDisableFailed
        }
        await load()
    }
}
