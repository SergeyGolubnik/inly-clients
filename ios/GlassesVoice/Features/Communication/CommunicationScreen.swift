//
//  CommunicationScreen.swift
//  Inly · Общение: вкладка
//
//  Что делает: первая вкладка «Общение» — заголовок; карточка «временно недоступно» (звонки выключены на сервере) или
//  ошибки загрузки; пустое состояние с двумя кнопками либо кнопки, контакты и недавние; предупреждение «Вам не смогут
//  дозвониться», только когда iOS запретила уведомления и нет VoIP (тихая проверка связи, владелец 19.10);
//  касание контакта — экран контакта push-переходом «как в WhatsApp» (владелец 12.10); листы: набор, «Добавить контакт»,
//  ссылка, открытая снаружи.
//  Зачем: звонок в ≤ 3 касания (план «Общение» §5); экран звонка показывает MainTabView поверх любой вкладки.
//  Связи: CommunicationViewModel, CommunicationEmptyView, CommunicationNewChatMenu, CommunicationContactsSection,
//  ContactChatScreen, CallSetupSheet, InviteSheet, IncomingLinkSheet, InlyScreenScaffold,
//  InlyHeroTitle, InlyErrorCard; MainTabView (вкладка), AppContainer.
//

import SwiftUI

/// Вкладка «Общение».
struct CommunicationScreen: View {
    /// Контейнер (листы создают свои модели из него).
    let container: AppContainer
    /// Модель вкладки.
    @State private var viewModel: CommunicationViewModel
    /// Текущий раздел простого режима.
    @State private var simplePage = SimpleChats.Page.favorites
    /// Открыть настройки уведомлений Inly в iOS.
    @Environment(\.openURL) private var openURL

    /// Вкладка над контейнером приложения.
    init(container: AppContainer) {
        self.container = container
        _viewModel = State(initialValue: CommunicationViewModel(container: container))
    }

    /// Список чатов в стеке навигации (экран контакта — push), листы.
    var body: some View {
        NavigationStack(path: $viewModel.path) {
            InlyScreenScaffold {
                // При выборе избранных кнопка SOS только мешала бы.
                if !viewModel.showsSimpleChats || simplePage != .choose {
                    SosEntryButton(sos: container.sos) { viewModel.sheet = .sos }
                }
                chatList
            }
            .id(simplePage)
            .safeAreaInset(edge: .bottom) {
                if viewModel.showsSimpleChats && simplePage == .choose {
                    Button { simplePage = .favorites } label: {
                        Text(L10n.Common.actionDone)
                            .inlyFont(.headline)
                            .frame(minHeight: InlySize.minTapHeight)
                    }
                    .buttonStyle(.inlyPrimary(.wide))
                    .padding(.horizontal, InlySpacing.s)
                    .accessibilityIdentifier(AccessibilityID.simpleDone)
                }
            }
            .onChange(of: viewModel.service.store.simpleMode) { _, _ in simplePage = .favorites }
            .refreshable { await viewModel.refresh() }
            .task { await viewModel.refreshKnownCalls() }
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(for: ContactRoute.self) { route in
                if let groupID = GroupChat.groupID(route.contactID), let groups = container.messages.groups,
                   let channels = container.channels, groups.find(groupID)?.group.isChannel == true {
                    ChannelScreen(viewModel: ChannelViewModel(groupID: groupID, channels: channels, groups: groups,
                                                             files: container.messages.store.files,
                                                             contactLabel: { container.communication.store.label(for: $0) }))
                } else {
                    // При замене чата из уведомления глубина стека та же. Новый маршрут должен получить свою
                    // @State-модель, иначе в шапке и в кнопке звонка остаётся предыдущая группа (ERR-0243).
                    ContactChatScreen(viewModel: ContactChatViewModel(container: container, contactID: route.contactID, messageID: route.messageID))
                        .id(route)
                }
            }
        }
        .task { await viewModel.onAppear() }
        .onChange(of: viewModel.pendingLinkCode) { _, code in
            if code != nil { viewModel.takePendingLink() }
        }
        .onChange(of: viewModel.pendingGroupCode) { _, code in
            if code != nil { viewModel.takePendingGroupLink() }
        }
        // Ссылка, пришедшая при открытом онбординге, — после его закрытия (ERR-0018).
        .onChange(of: container.onboarding.present) { _, shown in
            if !shown, viewModel.pendingLinkCode != nil || viewModel.pendingGroupCode != nil {
                Task { @MainActor in
                    // Полноэкранный онбординг должен уйти с экрана, иначе лист не покажется.
                    try? await Task.sleep(for: .milliseconds(600))
                    viewModel.takePendingLink()
                    viewModel.takePendingGroupLink()
                }
            }
        }
        .onChange(of: viewModel.pendingCallID) { _, id in
            if id != nil { viewModel.takePendingCall() }
        }
        .onChange(of: viewModel.pendingChatID) { _, id in
            if id != nil { viewModel.takePendingChat() }
        }
        .onChange(of: viewModel.isCallShown) { _, shown in viewModel.callShown(shown) }
        .sheet(item: $viewModel.sheet, onDismiss: { Task { await viewModel.sheetDismissed() } }) { sheet in
            sheetView(sheet)
        }
        // Вопрос по центру экрана (облачко `confirmationDialog` в iOS 26 всплывало у края и терялось); чат — из
        // `presenting`: закрытие вопроса обнуляет кандидата раньше, чем выполняется кнопка (приёмка 15.10).
        .alert(viewModel.deleteCandidate.map { L10n.Chat.listDeleteTitle($0.title) } ?? "", isPresented: deleteDialogShown,
               presenting: viewModel.deleteCandidate) { row in
            Button(L10n.Chat.listDeleteConfirm, role: .destructive) { Task { await viewModel.confirmDelete(row) } }
            Button(L10n.Common.actionCancel, role: .cancel) { viewModel.deleteCandidate = nil }
        } message: { _ in
            Text(L10n.Chat.listDeleteMessage)
        }
    }

    /// Временный просмотр всех чатов не меняет выбор и настройки.
    @ViewBuilder
    private var chatList: some View {
        if viewModel.showsSimpleChats && simplePage != .all {
            reachabilityBanner
            if viewModel.service.loadFailure != nil {
                InlyInlineBanner(symbol: InlySymbol.errorCircle, message: L10n.Communication.loadFailed,
                                 actionTitle: L10n.Communication.actionRetry, tone: .warning) {
                    Task { await viewModel.refresh() }
                }
            }
            SimpleChats(model: viewModel, page: $simplePage)
        } else {
            if viewModel.service.store.simpleMode && simplePage == .all {
                Button { simplePage = .favorites } label: {
                    Label(L10n.Simple.favorites, sova: InlySymbol.voiceCancel)
                        .inlyFont(.headline)
                        .frame(minHeight: InlySize.minTapHeight)
                }
                .buttonStyle(.inlySecondary(fullWidth: true))
                .accessibilityIdentifier(AccessibilityID.simpleFavorites)
            }
            header
            content
        }
    }

    /// Шапка «Чаты» и справа «+» (как в WhatsApp; владелец 15.10): одна кнопка вместо «Позвонить по ссылке» и «Добавить
    /// контакт»; в пустом состоянии и при выключенных звонках «+» нет — там свои большие кнопки или карточка.
    private var header: some View {
        HStack(alignment: .center, spacing: InlySpacing.m) {
            InlyHeroTitle(L10n.Chat.listTitle)
            Spacer(minLength: InlySpacing.s)
            if viewModel.isAvailable, !viewModel.showsEmptyState, viewModel.loadFailureText == nil {
                CommunicationNewChatMenu(onNewGroup: newGroupAction, onAddContact: viewModel.addContact,
                                         onCallByLink: viewModel.callByLink)
            }
        }
    }

    /// «Новая группа» в меню «+»; nil — группы выключены на сервере (C-0051).
    private var newGroupAction: (() -> Void)? {
        guard viewModel.groups != nil else { return nil }
        return { viewModel.newGroup() }
    }

    /// «Вам не смогут дозвониться» — тихая проверка связи нашла то, что исправит только пользователь (владелец 19.10).
    @ViewBuilder
    private var reachabilityBanner: some View {
        if let warning = viewModel.unreachableWarning, let url = CommunicationViewModel.notificationSettingsURL {
            InlyInlineBanner(symbol: InlySymbol.notifications, message: warning, actionTitle: L10n.Call.micOpenSettings,
                             tone: .warning) { openURL(url) }
        }
    }

    /// Состояние вкладки.
    @ViewBuilder
    private var content: some View {
        if viewModel.showsCallsUnavailable {
            InlyErrorCard(message: L10n.Communication.unavailable) { EmptyView() }
        } else if let failure = viewModel.loadFailureText {
            InlyErrorCard(message: failure) {
                Button(L10n.Communication.actionRetry) { Task { await viewModel.refresh() } }.buttonStyle(.inlySecondary)
            }
        } else if viewModel.isLoading {
            ProgressView().frame(maxWidth: .infinity)
        } else if viewModel.showsEmptyState {
            reachabilityBanner
            CommunicationEmptyView(onCallByLink: viewModel.callByLink, onAddContact: viewModel.addContact)
        } else {
            reachabilityBanner
            if let notice = viewModel.chatNotice {
                InlyInlineBanner(symbol: InlySymbol.errorCircle, message: notice, actionTitle: L10n.Common.actionClose,
                                 tone: .warning) { viewModel.chatNotice = nil }
            }
            if viewModel.showsSearch {
                InlySearchField(text: $viewModel.searchText, prompt: L10n.Communication.searchPrompt,
                                clearLabel: L10n.Common.actionClear)
            }
            if !viewModel.contactRows.isEmpty {
                CommunicationContactsSection(rows: viewModel.contactRows, onSelect: viewModel.open(contactID:),
                                             openSwipeID: $viewModel.openSwipeID, actions: viewModel.chatActions)
            }
            let found = viewModel.messageResults
            if !found.isEmpty {
                CommunicationMessageResultsSection(results: found, onSelect: viewModel.openMessage)
            }
            let archived = viewModel.archivedRows
            if !archived.isEmpty {
                CommunicationArchiveSection(rows: archived, isExpanded: $viewModel.showsArchived, openSwipeID: $viewModel.openSwipeID,
                                            actions: viewModel.chatActions, onSelect: viewModel.open(contactID:))
            }
        }
    }

    /// Вопрос «Удалить чат с …?» показан, пока есть кандидат.
    private var deleteDialogShown: Binding<Bool> {
        Binding(get: { viewModel.deleteCandidate != nil }, set: { if !$0 { viewModel.deleteCandidate = nil } })
    }

    /// Лист по виду.
    @ViewBuilder
    private func sheetView(_ sheet: CommunicationSheet) -> some View {
        switch sheet {
        case .callSetup(let target):
            CallSetupSheet(viewModel: CallSetupViewModel(container: container, target: target))
        case .sos:
            SosScreen(sos: container.sos, communication: container.communication)
        case .invite:
            InviteSheet(viewModel: InviteViewModel(container: container))
        case .incomingLink(let code):
            IncomingLinkSheet(viewModel: IncomingLinkViewModel(container: container, code: code))
        case .groupCreate:
            // Группы выключились, пока лист открывали, — пустой лист с «Закрыть» (ERR-0018: второй лист не показать).
            if let model = GroupCreateViewModel(container: container, onCreated: viewModel.groupCreated) {
                GroupCreateSheet(viewModel: model)
            } else {
                InlyErrorCard(message: L10n.Groups.errorUnavailable) { EmptyView() }
            }
        case .groupJoin(let code):
            if let model = GroupJoinViewModel(container: container, code: code, onOpened: viewModel.groupCreated) {
                GroupJoinSheet(viewModel: model)
            } else {
                InlyErrorCard(message: L10n.Groups.errorUnavailable) { EmptyView() }
            }
        }
    }
}

#if DEBUG
#Preview("Общение: контакты") {
    // Контейнер превью с демо-контактами.
    let container = AppContainer.preview()
    CommunicationScreen(container: container)
        .environment(container)
        .onAppear { CommunicationPreviewData.fill(container.communication) }
}

#Preview("Общение: пусто") {
    // Контейнер превью без контактов.
    let container = AppContainer.preview()
    CommunicationScreen(container: container)
        .environment(container)
        .onAppear { container.communication.loadDemo(contacts: [], recent: []) }
}
#endif
