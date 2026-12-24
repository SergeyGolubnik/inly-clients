//
//  GlassesVoiceUITests.swift
//  Inly · UI-тесты
//
//  Что делает: запускает приложение и проходит две вкладки — «Общение» и «Настройки»: покой при запуске, список
//  общения, полный список настроек; первый запуск (онбординг, лист «Уведомления», 26.09), снимки главных экранов и
//  визуальный обход для попиксельного сравнения «до/после».
//  Зачем: рефакторинг (ADR-0009) и правки кита не должны менять внешний вид и поведение; тест находит элементы
//  только по `AccessibilityID` и запускает приложение только с `LaunchArgument` из общего контракта (Contracts/).
//  Inly без ИИ, биллинга и аналитики (ADR-024…ADR-026): экранов «Помощник», «Перевод», «Баланс» и «Inly» нет —
//  вкладок две, тесты ходят только по ним.
//  Связи: Contracts/AccessibilityID.swift, Contracts/LaunchArgument.swift, Contracts/TabBarIndex.swift.
//  Правило (ADR-0045): каждый тест сразу после запуска сам открывает свою вкладку — выбранная вкладка запоминается, а
//  первой стоит «Общение»; Настройки — длинный список: до раздела — прокрутка (`scrollTo`).
//

import XCTest

/// UI-тесты приложения iPhone/iPad.
final class GlassesVoiceUITests: XCTestCase {
    /// Системный процесс SpringBoard — через него видны системные запросы разрешений.
    @MainActor private var springboard: XCUIApplication { XCUIApplication(bundleIdentifier: "com.apple.springboard") }

    /// Запуск ничего не спрашивает и не начинает звонок (`-stubBackend`: сервер без сети); вкладок ровно две и первая —
    /// «Общение» с пустым состоянием нового пользователя.
    @MainActor
    func testLaunchShowsTwoTabsAndAsksNothing() throws {
        let app = XCUIApplication()
        app.launchArguments += [LaunchArgument.skipReviewPrompt.rawValue, LaunchArgument.skipOnboarding.rawValue,
                                LaunchArgument.stubBackend.rawValue]
        app.launch()
        openCommunicationTab(app)
        XCTAssertTrue(app.buttons[AccessibilityID.communicationCallByLink].waitForExistence(timeout: 10),
                      "«Общение»: пустое состояние с «Позвонить по ссылке»")
        // iPad отдаёт полосу вкладок сверху как `tabBars`, iPhone — нижнюю панель: две кнопки в обоих случаях.
        XCTAssertEqual(app.tabBars.buttons.count, 2, "две вкладки: «Общение» и «Настройки»")
        XCTAssertFalse(app.alerts.firstMatch.exists)
        XCTAssertFalse(springboard.alerts.firstMatch.exists)
    }

    /// «Настройки» — вкладка с полным списком для пользователя: уведомления, тема, справка; разделы разработчика
    /// (сервер, ключи) скрыты до семи касаний заголовка «Конфиденциальность».
    @MainActor
    func testSettingsTabShowsUserSections() throws {
        let app = XCUIApplication()
        app.launchArguments += [LaunchArgument.skipReviewPrompt.rawValue, LaunchArgument.skipOnboarding.rawValue,
                                LaunchArgument.stubBackend.rawValue]
        app.launch()
        openSettingsTab(app)
        let tips = app.switches[AccessibilityID.settingsPushTips]
        scrollTo(tips, in: app)
        XCTAssertTrue(tips.waitForExistence(timeout: 5), "«Советы и новости»")
        let appearance = app.descendants(matching: .any)[AccessibilityID.appearancePicker]
        scrollTo(appearance, in: app)
        XCTAssertTrue(appearance.waitForExistence(timeout: 5), "тема оформления")
        let guide = app.buttons[AccessibilityID.openGuide]
        scrollTo(guide, in: app)
        XCTAssertTrue(guide.waitForExistence(timeout: 5), "«Как пользоваться приложением»")
        XCTAssertFalse(app.textFields[AccessibilityID.backendURLField].exists, "настройки сервера не видны")
        XCTAssertFalse(app.switches[AccessibilityID.telemetryToggle].exists, "сторонней аналитики в приложении нет")
    }

    /// Первый запуск (26.09, ADR-0018): после онбординга — лист «Уведомления»; «Разрешить» — системный запрос iOS;
    /// в Настройках — раздел «Уведомления» с включённым «Советы и новости». Снимки — в папку `GV_SHOTS`, если задана
    /// (`TEST_RUNNER_GV_SHOTS`).
    @MainActor
    func testPushConsentAfterOnboarding() throws {
        let app = XCUIApplication()
        app.launchArguments += [LaunchArgument.skipReviewPrompt.rawValue, LaunchArgument.stubBackend.rawValue,
                                LaunchArgument.firstLaunch.rawValue]
        app.launch()
        XCTAssertTrue(app.buttons[AccessibilityID.onboardingSkip].waitForExistence(timeout: 10), "первый запуск показывает онбординг")
        app.buttons[AccessibilityID.onboardingSkip].tap()
        // Первое нажатие ведёт к восстановлению и переносу (ERR-0383).
        XCTAssertTrue(app.buttons[AccessibilityID.onboardingRestore].waitForExistence(timeout: 5))
        app.buttons[AccessibilityID.onboardingSkip].tap()
        let allow = app.buttons[AccessibilityID.pushConsentAllow]
        XCTAssertTrue(allow.waitForExistence(timeout: 5), "после онбординга — лист «Уведомления»")
        XCTAssertTrue(app.buttons[AccessibilityID.pushConsentLater].exists)
        saveShot(app, "push-1-sheet")
        allow.tap()
        // Системный запрос iOS (на повторном прогоне его нет — разрешение уже дано): вторая кнопка — «Разрешить».
        let systemAllow = springboard.alerts.buttons.element(boundBy: 1)
        if systemAllow.waitForExistence(timeout: 5) {
            saveShot(springboard, "push-2-system-alert")
            systemAllow.tap()
        }
        XCTAssertTrue(allow.waitForNonExistence(timeout: 5), "лист закрывается после ответа")
        openSettingsTab(app)
        let tips = app.switches[AccessibilityID.settingsPushTips]
        scrollTo(tips, in: app)
        XCTAssertTrue(tips.waitForExistence(timeout: 5), "в Настройках есть раздел «Уведомления»")
        XCTAssertEqual(tips.value as? String, "1", "«Разрешить» включил советы и новости")
        saveShot(app, "push-3-settings")
        tips.switches.firstMatch.tap()
        XCTAssertEqual(tips.value as? String, "0", "выключатель отключает советы и новости")
        tips.switches.firstMatch.tap()
        XCTAssertEqual(tips.value as? String, "1")
    }

    /// Снимок экрана в папку `GV_SHOTS` (если задана) — проверка вида без Xcode.
    @MainActor private func saveShot(_ app: XCUIApplication, _ name: String) {
        guard let folder = ProcessInfo.processInfo.environment["GV_SHOTS"], !folder.isEmpty else { return }
        try? app.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: folder).appendingPathComponent("\(name).png"))
    }

    /// Вкладка «Общение» — первая (2.0): выбранная вкладка запоминается между запусками (13.10), поэтому тест сам
    /// возвращается на неё.
    @MainActor private func openCommunicationTab(_ app: XCUIApplication) {
        openTab(app, index: TabBarIndex.communication, id: AccessibilityID.tabCommunication, name: "communication tab")
    }

    /// Вкладка «Настройки» (15.10: вкладкой внизу вместо шестерёнки).
    @MainActor private func openSettingsTab(_ app: XCUIApplication) {
        openTab(app, index: TabBarIndex.settings, id: AccessibilityID.tabSettings, name: "settings tab")
    }

    /// Прокрутка вверх, пока элемент не появится на экране (ленивый список Настроек не держит строки ниже экрана).
    @MainActor private func scrollTo(_ element: XCUIElement, in app: XCUIApplication) {
        for _ in 0..<8 where !element.exists || !element.isHittable { app.swipeUp() }
    }

    /// Переход на вкладку: панель вкладок iPhone по индексу, иначе полоса вкладок (iPad) по идентификатору.
    @MainActor private func openTab(_ app: XCUIApplication, index: Int, id: String, name: String) {
        let tabBarButton = app.tabBars.buttons.element(boundBy: index)
        if tabBarButton.waitForExistence(timeout: 3) {
            tabBarButton.tap()
            return
        }
        let strip = app.buttons.matching(identifier: id).firstMatch
        XCTAssertTrue(strip.waitForExistence(timeout: 5), name)
        strip.tap()
    }

    /// Визуальный обход экранов (24.09, рефакторинг UI-кита): снимки «до» и «после» сравниваются попиксельно, чтобы
    /// перенос на кит и MVVM не менял внешний вид. Запускать на свежей установке (онбординг показывается сам).
    /// `-stubBackend` (24.09): сервер без сети — прод-бэкенд не трогается.
    @MainActor
    func testVisualTourScreenshots() throws {
        // Свежая установка без -demo: онбординг и лист уведомлений (отказ — лист больше не показывается).
        let app = XCUIApplication()
        app.launchArguments += [LaunchArgument.skipReviewPrompt.rawValue, LaunchArgument.resetConsent.rawValue,
                                LaunchArgument.stubBackend.rawValue]
        app.launch()
        // Снимок экрана как вложение с префиксом «tour-».
        let shot = { (name: String) in
            let attachment = XCTAttachment(screenshot: app.screenshot()); attachment.name = "tour-" + name; attachment.lifetime = .keepAlways; self.add(attachment)
        }
        // Номер страницы онбординга (не больше восьми — защита от бесконечного цикла).
        var page = 0
        while app.buttons[AccessibilityID.onboardingNext].waitForExistence(timeout: page == 0 ? 5 : 2) && page < 8 {
            page += 1
            shot("0-onboarding-\(page)")
            app.buttons[AccessibilityID.onboardingNext].tap()
        }
        // После онбординга — лист уведомлений (26.09, ADR-0018); без «Не сейчас» он закрывает нижние вкладки.
        if app.buttons[AccessibilityID.pushConsentLater].waitForExistence(timeout: 5) {
            shot("0-push-consent")
            app.buttons[AccessibilityID.pushConsentLater].tap()
        }
        // Первая вкладка — «Общение» (пустое состояние нового пользователя).
        openCommunicationTab(app)
        if app.buttons[AccessibilityID.communicationCallByLink].waitForExistence(timeout: 5) { shot("1-communication") }
        // Настройки: три кадра по мере прокрутки длинного списка.
        openSettingsTab(app)
        _ = app.switches[AccessibilityID.settingsPushTips].waitForExistence(timeout: 5)
        shot("2-settings-1")
        app.swipeUp()
        shot("2-settings-2")
        app.swipeUp()
        shot("2-settings-3")
        app.terminate()

        // Демо-режим (два контакта и переписка без сервера): список общения и чат.
        let demo = XCUIApplication()
        demo.launchArguments += [LaunchArgument.demo.rawValue, LaunchArgument.demoChats.rawValue,
                                 LaunchArgument.skipReviewPrompt.rawValue, LaunchArgument.skipOnboarding.rawValue,
                                 LaunchArgument.stubBackend.rawValue]
        demo.launch()
        let demoShot = { (name: String) in
            let attachment = XCTAttachment(screenshot: demo.screenshot()); attachment.name = "tour-" + name; attachment.lifetime = .keepAlways; self.add(attachment)
        }
        openCommunicationTab(demo)
        _ = demo.buttons[AccessibilityID.communicationCallByLink].waitForExistence(timeout: 10)
        sleep(1)
        demoShot("3-communication-demo")
        demo.terminate()
    }

    /// F34. Только сервер-заглушка и демо-контакты. Синтетический звонок проверяется в SimpleModeTests.
    @MainActor
    func testSimpleChats() throws {
        let app = XCUIApplication()
        let lang = ProcessInfo.processInfo.environment["SIMPLE_LANG"] ?? "ru"
        app.launchArguments += [LaunchArgument.demo.rawValue, LaunchArgument.demoChats.rawValue,
                                LaunchArgument.skipReviewPrompt.rawValue, LaunchArgument.skipOnboarding.rawValue,
                                LaunchArgument.stubBackend.rawValue, "-AppleLanguages", "(\(lang))"]
        func capture(_ name: String) {
            let shot = XCTAttachment(screenshot: app.screenshot())
            shot.name = "simple-" + name
            shot.lifetime = .keepAlways
            add(shot)
        }
        func button(_ id: String) throws -> XCUIElement {
            let element = app.buttons[id].firstMatch
            let exists = element.waitForExistence(timeout: 5)
            _ = try XCTUnwrap(exists ? element : nil, "Missing \(id)")
            XCTAssertGreaterThanOrEqual(element.frame.height, 44)
            XCTAssertLessThanOrEqual(element.frame.maxX, app.frame.maxX)
            XCTAssertGreaterThanOrEqual(element.frame.minX, app.frame.minX)
            XCTAssertFalse(element.label.isEmpty)
            return element
        }
        app.launch()
        openSettingsTab(app)
        let toggle = app.switches[AccessibilityID.simpleMode].firstMatch
        scrollTo(toggle, in: app)
        XCTAssertTrue(toggle.waitForExistence(timeout: 5))
        if toggle.value as? String != "1" { toggle.switches.firstMatch.tap() }
        XCTAssertEqual(toggle.value as? String, "1")
        capture("settings")
        openCommunicationTab(app)
        capture("start")
        try button(AccessibilityID.simpleChoose).tap()
        let first = try button(AccessibilityID.simpleOption)
        if !first.isSelected { first.tap() }
        XCTAssertTrue(first.isSelected)
        try app.performAccessibilityAudit(for: [.hitRegion, .textClipped, .sufficientElementDescription])
        capture("chooser")
        try button(AccessibilityID.simpleDone).tap()
        let call = try button(AccessibilityID.simpleCall)
        XCTAssertTrue(call.label.contains("Anna"))
        try app.performAccessibilityAudit(for: [.hitRegion, .textClipped, .sufficientElementDescription])
        capture("favorites")
        try button(AccessibilityID.simpleAll).tap()
        try button(AccessibilityID.simpleFavorites).tap()
        try button(AccessibilityID.simpleOpen).tap()
        let arrival = try button(AccessibilityID.simpleArrival)
        XCTAssertFalse(app.buttons[AccessibilityID.simpleShopping].exists)
        capture("chat")
        arrival.tap()
        capture("phrases")
        app.terminate()
        app.launch()
        openCommunicationTab(app)
        XCTAssertTrue(try button(AccessibilityID.simpleCall).label.contains("Anna"))
        try button(AccessibilityID.simpleOpen).tap()
        XCTAssertTrue(try button(AccessibilityID.simpleArrival).exists)
        let composer = app.textViews.firstMatch.exists ? app.textViews.firstMatch : app.textFields.firstMatch
        XCTAssertTrue(composer.waitForExistence(timeout: 5))
        composer.tap()
        capture("keyboard")
        app.terminate()
        app.launch()
        openCommunicationTab(app)
        try button(AccessibilityID.simpleChoose).tap()
        try button(AccessibilityID.simpleOption).tap()
        try button(AccessibilityID.simpleDone).tap()
        XCTAssertFalse(app.buttons[AccessibilityID.simpleCall].exists)
        openSettingsTab(app)
        scrollTo(toggle, in: app)
        toggle.switches.firstMatch.tap()
        XCTAssertEqual(toggle.value as? String, "0")
        openCommunicationTab(app)
        XCTAssertFalse(app.buttons[AccessibilityID.simpleChoose].exists)
    }

    /// F36, F37. Отметка и геопозиция в демо-чате: RU светлая, DE тёмная, EN с крупным шрифтом. Точка — от симулятора
    /// (`simctl location set`), разрешение — заранее (`simctl privacy grant location`); иначе снимок листа с отказом.
    @MainActor
    func testArrivalAndLocationCards() throws {
        for (lang, dark, size) in [("ru", false, "L"), ("de", true, "L"), ("en", false, "AccessibilityXL")] {
            XCUIDevice.shared.appearance = dark ? .dark : .light
            let app = XCUIApplication()
            app.launchArguments += [LaunchArgument.demo.rawValue, LaunchArgument.demoChat.rawValue,
                                    LaunchArgument.skipReviewPrompt.rawValue, LaunchArgument.skipOnboarding.rawValue,
                                    LaunchArgument.stubBackend.rawValue, "-AppleLanguages", "(\(lang))",
                                    "-UIPreferredContentSizeCategoryName", "UICTContentSizeCategory\(size)"]
            func capture(_ name: String) {
                let shot = XCTAttachment(screenshot: app.screenshot())
                shot.name = "cards-\(lang)-\(name)"
                shot.lifetime = .keepAlways
                add(shot)
            }
            func tap(_ element: XCUIElement, _ what: String) throws {
                let exists = element.waitForExistence(timeout: 8)
                if !exists { capture("missing") }
                _ = try XCTUnwrap(exists ? element : nil, "\(lang): нет \(what)")
                for _ in 0..<4 where !element.isHittable { app.swipeUp() }
                element.tap()
            }
            app.launch()
            try tap(app.buttons[AccessibilityID.chatMenu].firstMatch, "меню чата")
            try tap(app.buttons[AccessibilityID.chatArrival].firstMatch, "отметка в меню")
            let phrase = app.buttons[AccessibilityID.arrivalPhrase].firstMatch
            XCTAssertTrue(phrase.waitForExistence(timeout: 5))
            XCTAssertGreaterThanOrEqual(phrase.frame.height, 44)
            capture("1-phrases")
            try tap(phrase, "фраза")
            sleep(1)
            capture("2-arrival")
            func openSheet() throws {
                try tap(app.buttons[AccessibilityID.chatAttach].firstMatch, "скрепка")
                try tap(app.buttons.matching(NSPredicate(format: "label IN %@", ["Геопозиция", "Standort", "Location"])).firstMatch, "геопозиция")
            }
            try openSheet()
            XCTAssertTrue(app.buttons[AccessibilityID.locationSend].firstMatch.waitForExistence(timeout: 10))
            sleep(2)
            capture("3-sheet")
            try tap(app.buttons[AccessibilityID.locationSend].firstMatch, "отправить точку")
            sleep(3)
            capture("4-point")
            try openSheet()
            try tap(app.buttons[AccessibilityID.locationStart].firstMatch, "начать")
            let stop = app.buttons[AccessibilityID.locationStop].firstMatch
            XCTAssertTrue(stop.waitForExistence(timeout: 5))
            sleep(3)
            capture("5-live")
            let show = app.buttons.matching(identifier: AccessibilityID.locationShow)
            try tap(show.element(boundBy: max(show.count - 1, 0)), "показать на карте")
            sleep(3)
            capture("6-map")
            try tap(app.navigationBars.buttons.firstMatch, "закрыть карту")
            try tap(stop, "остановить")
            sleep(1)
            XCTAssertFalse(stop.exists)
            capture("7-ended")
            app.terminate()
        }
        XCUIDevice.shared.appearance = .light
    }

    /// Кадры магазина (C-0036): список чатов, чат, настройки на en/ru/de; вложения «store-<язык>-<N>».
    @MainActor
    func testStoreScreenshots() throws {
        for (lang, locale) in [("en", "en_US"), ("ru", "ru_RU"), ("de", "de_DE")] {
            for (index, chat) in [LaunchArgument.demoChats, LaunchArgument.demoChat].enumerated() {
                let app = XCUIApplication()
                app.launchArguments += [LaunchArgument.demo.rawValue, chat.rawValue,
                                        LaunchArgument.skipReviewPrompt.rawValue, LaunchArgument.skipOnboarding.rawValue,
                                        LaunchArgument.stubBackend.rawValue, "-AppleLanguages", "(\(lang))", "-AppleLocale", locale]
                app.launch()
                if index == 0 { openCommunicationTab(app) }
                sleep(3)
                // Чат: долистать до последних сообщений (иначе лента обрезана снизу, C-0037).
                if index == 1 { app.scrollViews.firstMatch.swipeUp(); sleep(2) }
                let shot = { (name: String) in
                    let attachment = XCTAttachment(screenshot: app.screenshot()); attachment.name = "store-\(lang)-" + name
                    attachment.lifetime = .keepAlways; self.add(attachment)
                }
                shot(index == 0 ? "1-chats" : "2-chat")
                if index == 0 {
                    openSettingsTab(app)
                    sleep(2)
                    shot("3-settings")
                }
                app.terminate()
            }
        }
    }

    /// iPad (C-0019): чат в обеих ориентациях и с клавиатурой. Только на iPad; снимки — вложения «ipad-».
    @MainActor
    func testIPadChatRotationAndKeyboard() throws {
        try XCTSkipUnless(UIDevice.current.userInterfaceIdiom == .pad, "только iPad")
        let app = XCUIApplication()
        app.launchArguments += [LaunchArgument.demo.rawValue, LaunchArgument.demoChat.rawValue,
                                LaunchArgument.skipReviewPrompt.rawValue, LaunchArgument.skipOnboarding.rawValue,
                                LaunchArgument.stubBackend.rawValue]
        app.launch()
        let shot = { (name: String) in
            let attachment = XCTAttachment(screenshot: app.screenshot()); attachment.name = "ipad-" + name; attachment.lifetime = .keepAlways; self.add(attachment)
        }
        sleep(3)
        XCUIDevice.shared.orientation = .portrait
        shot("1-chat-portrait")
        XCUIDevice.shared.orientation = .landscapeLeft
        sleep(2)
        shot("2-chat-landscape")
        let field = app.textViews.firstMatch.exists ? app.textViews.firstMatch : app.textFields.firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: 5))
        field.tap()
        sleep(2)
        shot("3-chat-landscape-keyboard")
        XCUIDevice.shared.orientation = .portrait
        sleep(2)
        shot("4-chat-portrait-keyboard")
    }
}
