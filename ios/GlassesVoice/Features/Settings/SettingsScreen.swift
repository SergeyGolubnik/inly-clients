//
//  SettingsScreen.swift
//  Inly · Настройки
//
//  Что делает: лист «Настройки» — композиция разделов: тема оформления, коммуникация (вместе с переносом на новый
//  телефон), уведомления, микрофон, конфиденциальность, мои данные, блокировка, резервная фраза и копия переписки
//  (C-0050, C-0065); в DEBUG после семи касаний заголовка «Конфиденциальность» — разделы разработчика; «Готово»
//  закрывает лист.
//  Зачем: MVVM (ADR-0009) — экран только собирает подвью, состояние и команды — у SettingsViewModel. Владелец,
//  19.09: пользователю — ничего о сервере, ключах и режимах; только то, что он может менять сам.
//  Inly без ИИ (ADR-025): разделов «Баланс», «Ассистент» и «Память» нет — их экраны убраны.
//  Связи: SettingsViewModel, Settings*Section, SettingsRecoverySection, SettingsBackupSection, TransferSendScreen,
//  RecoveryCreateScreen, DeveloperSettingsSections (DEBUG), OnboardingScreen (лист инструкции),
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
    /// Раздел «Резервная фраза» (C-0050): тоже создаётся в init (ERR-0085).
    @State private var recoverySettings: RecoverySettingsViewModel
    /// Открыт лист «Перенести на новый телефон» (C-0065).
    @State private var isTransferPresented = false
    /// Лист «SOS близким» (C-0117).
    @State private var isSosPresented = false

    /// Копия переписки (C-0065): раздел «Копия переписки».
    private let backup: ChatBackup
    /// Перенос на новый телефон (C-0065): лист по строке Настроек.
    private let transfer: TransferService
    /// Открыт вкладкой внизу (15.10) — без «Готово»; иначе листом (превью, старые входы).
    private let isTab: Bool

    /// Экран поверх готовой модели; `recovery`, `backup` и `transfer` — сервисы резервной фразы, копии и переноса.
    init(viewModel: SettingsViewModel, lock: AppLock, isTab: Bool = false, recovery: RecoveryService,
         backup: ChatBackup, transfer: TransferService) {
        _viewModel = State(initialValue: viewModel)
        _lockSettings = State(initialValue: AppLockSettingsViewModel(lock: lock))
        _recoverySettings = State(initialValue: RecoverySettingsViewModel(provider: recovery))
        self.backup = backup
        self.transfer = transfer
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
                // Порядок (C-0124): я и близкие → ежедневное → вид → защита → устройства → справка → удаление в самом низу.
                SettingsProfileSection(displayName: Bindable(container.communication.store).displayName) {
                    SettingsProfilePhotoRow(viewModel: ProfilePhotoViewModel(container: container))
                }
                SosSettingsSection(sos: container.sos) { isSosPresented = true }
                SettingsNotificationsSection(isTipsEnabled: $viewModel.isPushTipsEnabled, footer: viewModel.notificationsFooter,
                                             systemSettingsURL: viewModel.notificationSettingsURL,
                                             showsEnable: viewModel.showsEnableNotifications, onEnable: viewModel.enableNotifications)
                SettingsCommunicationSection(startsOnSpeaker: Bindable(container.communication.store).callStartsOnSpeaker,
                                             showsMessages: container.features.messagesAvailable) {
                    BlockedContactsScreen(viewModel: BlockedContactsViewModel(container: container))
                } privacyDestination: {
                    ChatPrivacyScreen(viewModel: ChatPrivacyViewModel(container: container))
                } storageDestination: {
                    SettingsStorageScreen(viewModel: SettingsStorageViewModel(container: container))
                }
                SettingsAppearanceSection(appearance: $viewModel.appearance,
                                          simpleMode: Bindable(container.communication.store).simpleMode)
                SettingsReadingSection(textSize: $viewModel.readingTextSize, contrast: $viewModel.readingContrast,
                                       bold: $viewModel.readingBold)
                if let lockSettings { SettingsLockSection(viewModel: lockSettings) }
                if viewModel.deleteState != .done {
                    SettingsRecoverySection(viewModel: recoverySettings)
                    SettingsBackupSection(backup: backup)
                }
                devicesSection
                SettingsHelpSection(reviewURL: viewModel.reviewURL, onOpenGuide: viewModel.openGuide)
                SettingsPrivacySection(policyURL: viewModel.privacyURL, onUnlockDeveloper: viewModel.unlockDeveloper)
                if viewModel.showsMyDataSection {
                    SettingsMyDataSection(deleteTitle: viewModel.deleteState.buttonTitle,
                                          canDelete: viewModel.canDeleteData,
                                          isConfirmationPresented: $viewModel.isDeleteConfirmationPresented,
                                          onDelete: viewModel.requestDeletion, onConfirm: viewModel.confirmDeletion,
                                          accountDeleted: viewModel.deleteState == .done)
                }
            }
            .inlyFormBackdrop()
            // Клавиатура закрывает вкладки: прокрутка её убирает (ERR-0385).
            .scrollDismissesKeyboard(.immediately)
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
        // Состояние резервной фразы (C-0050): грузим на экране — у секции формы задача могла не запуститься (ERR-0085).
        .task { if viewModel.deleteState != .done { await recoverySettings.load() } }
        // Ввод кода-пароля на весь экран (C-0047).
        .fullScreenCover(item: Binding(get: { pinFlow }, set: { lockSettings?.flow = $0 })) { flow in
            if let lockSettings { PinFlowScreen(flow: flow, viewModel: lockSettings) }
        }
        // Создание резервной фразы на весь экран (C-0050): у секции формы cover не показывается (ERR-0080).
        .fullScreenCover(isPresented: Binding(get: { recoverySettings.isCreating },
                                              set: { shown in if !shown { recoverySettings.finishCreate() } })) {
            RecoveryCreateScreen(viewModel: recoverySettings.create) { recoverySettings.finishCreate() }
        }
        #if DEBUG
        .onChange(of: focusedSecret) { _, _ in viewModel.commitSecrets() }
        #endif
        .onDisappear { viewModel.commitSecrets() }
        .sheet(isPresented: $viewModel.isGuidePresented) {
            OnboardingScreen(onboarding: container.onboarding, onDone: viewModel.closeGuide)
        }
        .sheet(isPresented: $isSosPresented) {
            SosScreen(sos: container.sos, communication: container.communication)
        }
        // Перенос на новый телефон (C-0065): лист поверх Настроек, новый телефон показывает QR.
        .sheet(isPresented: $isTransferPresented) {
            TransferSendScreen(viewModel: TransferSendViewModel(provider: transfer))
        }
    }

    /// Устройства: «Связанные устройства» и перенос на новый телефон (C-0065), пока учётная запись жива.
    private var devicesSection: some View {
        Section {
            NavigationLink {
                LinkedDevicesScreen(viewModel: LinkedDevicesViewModel(container: container))
            } label: {
                Label(L10n.LinkedDevices.title, sova: InlySymbol.phone)
            }
            if viewModel.deleteState != .done {
                Button { isTransferPresented = true } label: { Label(L10n.Transfer.settingsRow, sova: InlySymbol.phone) }
            }
        }
    }
}

#if DEBUG
#Preview("Настройки") {
    // Контейнер превью.
    let container = AppContainer.preview()
    SettingsScreen(viewModel: SettingsViewModel(container: container), lock: container.appLock,
                   recovery: container.recovery, backup: container.chatBackup, transfer: container.transfer)
        .environment(container)
}

#endif
