//
//  GlassesVoiceApp.swift
//  Inly · Оболочка: вход в приложение
//
//  Что делает: точка входа приложения iPhone — создаёт контейнер зависимостей один раз, запускает побочные эффекты
//  старта и показывает корневой экран с контейнером в окружении.
//  Зачем: всё, что живёт всё время работы приложения, создаёт `AppContainer` (ADR-0009); экраны получают
//  зависимости из окружения, а не из синглтонов.
//  Связи: AppContainer, AppRootView, AppDelegate (токен APNs), PushLink (ссылки `inly://` событий App Store).
//  Очков Meta и CarPlay нет (ADR-025).
//

import Intents
import SwiftUI

/// Приложение Inly для iPhone и iPad.
@main
struct GlassesVoiceApp: App {
    /// Делегат UIKit: токен APNs для пушей (26.09, ADR-0018).
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    /// Контейнер зависимостей (создаётся один раз на процесс).
    @State private var container: AppContainer

    /// Создаёт контейнер и запускает побочные эффекты старта (пуши, CallKit, звонки).
    init() {
        // Телефон стёрт после переноса (ERR-0092): довести стирание до конца, пока никто не прочитал настройки.
        PhoneWipe.runIfPending()
        // Контейнер этого запуска (режим — по окружению и аргументам).
        let container = AppContainer.live()
        container.launch()
        _container = State(initialValue: container)
    }

    /// Единственное окно — корневой экран.
    var body: some Scene {
        WindowGroup {
            AppRootView(container: container)
                .environment(container)
                // Своя ссылка внутри приложения (карточка ссылки в чате, пост канала): iOS не отдаёт приложению
                // его же Universal Link и открывает Safari — `/g/`, `/c/`, `/u/` разбираем сами (мега-тест C-0073).
                .environment(\.openURL, OpenURLAction { url in
                    guard url.scheme?.lowercased() == "https" else { return .systemAction }
                    if let code = InviteLinkParser.groupCode(from: url) {
                        container.navigation.openGroupLink(code: code)
                    } else if let code = InviteLinkParser.code(from: url) {
                        container.navigation.openLink(code: code)
                    } else if let contactID = PhoneContactsStore.contactID(from: url) {
                        container.navigation.openChat(contactID: contactID)
                    } else {
                        return .systemAction
                    }
                    return .handled
                })
                .onOpenURL { url in
                    // Ссылка события App Store `inly://translator` (старые пуши) — переход как у касания пуша (07.10).
                    if let link = PushLink(url: url) {
                        container.navigation.open(link)
                        return
                    }
                    // Визитка в «Контактах» телефона `inly://u/<id>` (C-0018): чат контакта.
                    if let contactID = PhoneContactsStore.contactID(from: url) {
                        container.navigation.openChat(contactID: contactID)
                        return
                    }
                    // Ссылка группы `inly://g/<код>` (C-0051): лист вступления.
                    if let code = InviteLinkParser.groupCode(from: url) {
                        container.navigation.openGroupLink(code: code)
                        return
                    }
                    // Ссылка «Общения» `inly://c/<код>` (запасная к Universal Link).
                    if let code = InviteLinkParser.code(from: url) {
                        container.navigation.openLink(code: code)
                        return
                    }
                }
                .onContinueUserActivity(NSUserActivityTypeBrowsingWeb) { activity in
                    // Universal Link группы `https://inly.chat/g/<код>` (C-0051): лист вступления.
                    if let url = activity.webpageURL, let code = InviteLinkParser.groupCode(from: url) {
                        container.navigation.openGroupLink(code: code)
                    } else if let url = activity.webpageURL, let code = InviteLinkParser.code(from: url) {
                        // Universal Link `https://inly.chat/c/<код>` (и старый хост): звонок или приглашение «Общения».
                        container.navigation.openLink(code: code)
                    } else if let url = activity.webpageURL, let contactID = PhoneContactsStore.contactID(from: url) {
                        // Визитка `https://inly.chat/u/<id>` из «Контактов» телефона (C-0018): чат контакта.
                        container.navigation.openChat(contactID: contactID)
                    }
                }
                .onContinueUserActivity("INStartCallIntent") { activity in
                    // Звонок из «Контактов» / «Недавних» (C-0018): handle CallKit — id контакта Inly.
                    let intent = activity.interaction?.intent as? INStartCallIntent
                    if let contactID = intent?.contacts?.first?.personHandle?.value, !contactID.isEmpty {
                        container.navigation.openCall(contactID: contactID)
                    }
                }
        }
    }
}
