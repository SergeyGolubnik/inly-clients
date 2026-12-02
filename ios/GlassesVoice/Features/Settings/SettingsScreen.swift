//
//  SettingsScreen.swift
//  Inly · Настройки
//
//  Что делает: лист «Настройки» — композиция разделов: тема оформления, коммуникация, уведомления, микрофон,
//  конфиденциальность, мои данные; в DEBUG после семи касаний заголовка «Конфиденциальность» — разделы разработчика;
//  «Готово» закрывает лист.
//  Зачем: MVVM (ADR-0009) — экран только собирает подвью, состояние и команды — у SettingsViewModel. Владелец,
//  19.09: пользователю — ничего о сервере, ключах и режимах; только то, что он может менять сам.
//  Inly без ИИ (ADR-025): разделов «Баланс», «Ассистент» и «Память» нет — их экраны убраны.
//  Связи: SettingsViewModel, Settings*Section, DeveloperSettingsSections (DEBUG), OnboardingScreen (лист инструкции),
//  AccessibilityID.settingsDone.
//

import SwiftUI

/// Лист «Настройки».
struct SettingsScreen: View {
    /// Модель листа (создаётся один раз на показ листа).
    @State private var viewModel: SettingsViewModel
    #if DEBUG
    /// Поле секрета в фокусе: смена фокуса сохраняет черновики (ERR-0014).
    @FocusState private var focusedSecret: SettingsSecretField?
    #endif
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss
    /// Контейнер зависимостей из окружения — для экранов, открываемых отсюда листом.
    @Environment(AppContainer.self) private var container

    /// Раздел «Блокировка» (C-0047): создаётся в init — ленивое создание в onAppear на iPhone оставляло nil (ERR-0085).
    @State private var lockSettings: AppLockSettingsViewModel?

    /// Открыт вкладкой внизу (15.10) — без «Готово»; иначе листом (превью, старые входы).
    private let isTab: Bool

    /// Экран поверх готовой модели.
    init(viewModel: SettingsViewModel, lock: AppLock, isTab: Bool = false) {
        _viewModel = State(initialValue: viewModel)
        _lockSettings = State(initialValue: AppLockSettingsViewModel(lock: lock))
        self.isTab = isTab
    }

    /// Разделы настроек и кнопка «Готово».
    var body: some View {
        // Открытый ввод кода читается в body — иначе SwiftUI не следит за его сменой (C-0047).
        let pinFlow = lockSettings?.flow
        return NavigationStack {
            Form {
                #if DEBUG
                if viewModel.isDeveloperUnlocked {
                    DeveloperSettingsSections(viewModel: viewModel, focusedSecret: $focusedSecret)
                }
                #endif
                SettingsCommunicationSection(displayName: Bindable(container.communication.store).displayName,
                                             startsOnSpeaker: Bindable(container.communication.store).callStartsOnSpeaker,
                                             showsMessages: container.features.messagesAvailable) {
                    BlockedContactsScreen(viewModel: BlockedContactsViewModel(container: container))
                } privacyDestination: {
                    ChatPrivacyScreen(viewModel: ChatPrivacyViewModel(container: container))
                } storageDestination: {
                    SettingsStorageScreen(viewModel: SettingsStorageViewModel(container: container))
                } devicesDestination: {
                    LinkedDevicesScreen(viewModel: LinkedDevicesViewModel(container: container))
                } photoRow: {
                    SettingsProfilePhotoRow(viewModel: ProfilePhotoViewModel(container: container))
                }
                SettingsNotificationsSection(isTipsEnabled: $viewModel.isPushTipsEnabled, footer: viewModel.notificationsFooter,
                                             systemSettingsURL: viewModel.notificationSettingsURL,
                                             showsEnable: viewModel.showsEnableNotifications, onEnable: viewModel.enableNotifications)
                SettingsAppearanceSection(appearance: $viewModel.appearance)
                SettingsHelpSection(reviewURL: viewModel.reviewURL, onOpenGuide: viewModel.openGuide)
                if let lockSettings { SettingsLockSection(viewModel: lockSettings) }
                SettingsPrivacySection(policyURL: viewModel.privacyURL, onUnlockDeveloper: viewModel.unlockDeveloper)
                if viewModel.showsMyDataSection {
                    SettingsMyDataSection(deleteTitle: viewModel.deleteState.buttonTitle,
                                          canDelete: viewModel.canDeleteData,
                                          isConfirmationPresented: $viewModel.isDeleteConfirmationPresented,
                                          onDelete: viewModel.requestDeletion, onConfirm: viewModel.confirmDeletion)
                }
            }
            .inlyFormBackdrop()
            .navigationTitle(L10n.Common.screenSettings)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                if !isTab {
                    ToolbarItem(placement: .confirmationAction) {
                        Button(L10n.Common.actionDone) { dismiss() }
                            .accessibilityIdentifier(AccessibilityID.settingsDone)
                    }
                }
            }
        }
        // Секреты DEBUG-полей: черновики из настроек при открытии, сохранение при смене фокуса и закрытии (ERR-0014).
        .onAppear {
            viewModel.loadSecretDrafts()
        }
        // Ввод кода-пароля на весь экран (C-0047).
        .fullScreenCover(item: Binding(get: { pinFlow }, set: { lockSettings?.flow = $0 })) { flow in
            if let lockSettings { PinFlowScreen(flow: flow, viewModel: lockSettings) }
        }
        #if DEBUG
        .onChange(of: focusedSecret) { _, _ in viewModel.commitSecrets() }
        #endif
        .onDisappear { viewModel.commitSecrets() }
        .sheet(isPresented: $viewModel.isGuidePresented) {
            OnboardingScreen(onboarding: container.onboarding, onDone: viewModel.closeGuide)
        }
    }
}

#if DEBUG
#Preview("Настройки") {
    // Контейнер превью.
    let container = AppContainer.preview()
    SettingsScreen(viewModel: SettingsViewModel(container: container), lock: container.appLock)
        .environment(container)
}

#endif
