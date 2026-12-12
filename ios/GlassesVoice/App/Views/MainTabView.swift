//
//  MainTabView.swift
//  Inly · Оболочка приложения · Подвью
//
//  Что делает: панель вкладок — перебирает `AppTab.allCases` и ставит в каждую вкладку свой экран с подписью,
//  символом и идентификатором.
//  Зачем: корневой экран только собирает вкладки и модальные окна; порядок вкладок задаёт `AppTab` (не менять).
//  Связи: AppRootView, AppTab(+Display), CommunicationScreen, SettingsScreen (+SettingsViewModel), AppContainer,
//  CallWindowPresenter (экран звонка в своём окне).
//

import SwiftUI

/// Вкладки «Общение» и «Настройки».
struct MainTabView: View {
    /// Контейнер зависимостей: из него экраны вкладок берут движки и сервисы.
    let container: AppContainer
    /// Модель экрана звонка: звонок показывается поверх любой вкладки (по ссылке, контакту, «Сове», Siri).
    @State private var call: CallViewModel
    /// Окно экрана звонка над листами приложения (ERR-0206).
    @State private var callWindow = CallWindowPresenter()
    /// Модель экрана группового звонка: окно поверх вкладок, пока идёт звонок группы (C-0071).
    @State private var groupCall: GroupCallViewModel
    /// Окно группового звонка — своё, чтобы 1:1 и группа не гасили друг друга.
    @State private var groupCallWindow = CallWindowPresenter()

    /// Вкладки над контейнером приложения.
    init(container: AppContainer) {
        self.container = container
        _call = State(initialValue: CallViewModel(container: container))
        _groupCall = State(initialValue: GroupCallViewModel(container: container))
    }

    /// Плашка свёрнутого звонка, вкладки под ней и экран звонка поверх всего.
    var body: some View {
        // Свёрнутый звонок — плашка над вкладками (фаза 5, «как в WhatsApp»): вкладки сдвигаются под неё целиком —
        // вставка безопасной области у `TabView` до заголовков экранов не доходила (12.10, симулятор).
        VStack(spacing: 0) {
            if call.showsMiniBar {
                TimelineView(.periodic(from: .now, by: 1)) { context in
                    InlyCallMiniBar(title: L10n.Call.miniBarReturn, detail: call.miniBarDetail(at: context.date), avatar: call.peerAvatar,
                                    action: call.restore)
                }
                .background(InlyColor.accent.ignoresSafeArea(edges: .top))
                .accessibilityIdentifier(AccessibilityID.callMiniBar)
                .transition(.move(edge: .top))
            }
            tabs
        }
        .animation(.default, value: call.showsMiniBar)
        // Экран звонка — в своём окне над приложением, а не `fullScreenCover` и не слоем `overlay`: звонок начинается
        // из листов (набор, карточка контакта, ссылка) — показ поверх закрывающегося листа UIKit молча отбрасывает,
        // а слой оказывался под открытым листом (ERR-0206, 12.10).
        .onChange(of: call.isPresented, initial: true) { _, presented in
            if presented { callWindow.show(callScreen) } else { callWindow.hide() }
        }
        // Групповой звонок — тем же приёмом и в своём окне: 1:1 и группа друг друга не закрывают (C-0071 Ф6).
        .onChange(of: groupCall.isPresented, initial: true) { _, presented in
            if presented { groupCallWindow.show(groupCallScreen) } else { groupCallWindow.hide() }
        }
    }

    /// Экран группового звонка для окна звонка: окружение и тема — как у вкладок.
    private var groupCallScreen: some View {
        GroupCallScreen(viewModel: groupCall)
            .ignoresSafeArea(.container, edges: .bottom)
            .environment(container)
            .tint(InlyColor.accent)
            .preferredColorScheme(.dark)
    }

    /// Экран звонка для окна звонка: окружение и тема — как у вкладок.
    private var callScreen: some View {
        CallScreen(viewModel: call)
            .ignoresSafeArea(.container, edges: .bottom)
            .environment(container)
            .tint(InlyColor.accent)
            .preferredColorScheme(.dark)
    }

    /// Панель вкладок в порядке `AppTab.allCases`; выбранная вкладка — в `AppNavigation` (касание пуша, 26.09).
    private var tabs: some View {
        // Привязка выбранной вкладки.
        @Bindable var navigation = container.navigation
        return TabView(selection: $navigation.tab) {
            ForEach(AppTab.allCases) { tab in
                // Идентификаторы вкладок видны XCUITest на iPad (полоса вкладок сверху); на iPhone панель вкладок их
                // не отдаёт (проверено 24.09, iOS 26.5) — UI-тесты там берут кнопку панели по номеру.
                screen(for: tab)
                    .tabItem { Label(tab.title, sova: tab.symbol).accessibilityIdentifier(tab.accessibilityID) }
                    .tag(tab)
            }
        }
        .tint(InlyColor.accent)
        // Формы, списки и прокрутка — во всю ширину, поля 5 pt (владелец 15.10); каркасы задают то же явно.
        .contentMargins(.horizontal, InlySpacing.screenSide, for: .scrollContent)
    }

    /// Экран вкладки.
    @ViewBuilder
    private func screen(for tab: AppTab) -> some View {
        switch tab {
        case .communication: CommunicationScreen(container: container)
        case .settings: SettingsScreen(viewModel: SettingsViewModel(container: container), lock: container.appLock,
                                       isTab: true, recovery: container.recovery, backup: container.chatBackup,
                                       transfer: container.transfer)
        }
    }
}

#if DEBUG
#Preview("Вкладки: демо") {
    // Контейнер превью с демо-репликами и субтитрами.
    let container = AppContainer.preview()
    MainTabView(container: container)
        .environment(container)
        .preferredColorScheme(.dark)
}

#Preview("Вкладки: пусто") {
    // Контейнер превью без демо-данных.
    let container = AppContainer.preview()
    MainTabView(container: container)
        .environment(container)
        .preferredColorScheme(.dark)
}
#endif
