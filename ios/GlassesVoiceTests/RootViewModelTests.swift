//
//  RootViewModelTests.swift
//  Inly · Юнит-тесты (оболочка)
//
//  Что делает: проверяет RootViewModel — подпись настроек подключения (токен владельца и адрес сервера), тему
//  оформления и появление экрана (онбординг при первом запуске).
//  Зачем: логика корневого экрана переехала из AppRootView во ViewModel (ADR-0009, фаза 4.1); карточки оценки,
//  согласия на ИИ и синхронизации с часами в Inly нет (ADR-024, ADR-025).
//  Связи: RootViewModel, AppContainer (режим превью на своём наборе UserDefaults), InMemorySecureStore,
//  StubSessionClientFactory, PreviewMicrophonePermission.
//

import XCTest
@testable import GlassesVoice

/// RootViewModel: подпись настроек, тема, появление экрана.
@MainActor
final class RootViewModelTests: XCTestCase {
    /// Контейнер превью на отдельном наборе UserDefaults.
    private func makeContainer() throws -> AppContainer {
        // Имя набора UserDefaults теста.
        let suiteName = "RootViewModelTests.\(UUID().uuidString)"
        // Набор UserDefaults теста.
        let suite = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        addTeardownBlock { suite.removePersistentDomain(forName: suiteName) }
        // Настройки без Keychain.
        let settings = AppSettings(defaults: suite, secureStore: InMemorySecureStore())
        return AppContainer(mode: .preview, settings: settings, defaults: suite, clients: StubSessionClientFactory(),
                            microphone: PreviewMicrophonePermission())
    }

    /// Подпись настроек подключения — токен владельца и адрес сервера из настроек.
    func testConnectionSignatureFollowsSettings() throws {
        // Контейнер и модель теста.
        let container = try makeContainer()
        let model = RootViewModel(container: container)
        XCTAssertEqual(model.connectionSignature, RootViewModel.ConnectionSignature(appToken: "", backendURL: "https://inly.chat"))
        container.settings.updateAppToken("owner-token")
        container.settings.backendURLString = "https://api.example.com"
        XCTAssertEqual(model.connectionSignature,
                       RootViewModel.ConnectionSignature(appToken: "owner-token", backendURL: "https://api.example.com"))
    }

    /// Тема оформления — из настроек (владелец 16.10): смена видна сразу.
    func testAppearanceFollowsSettings() throws {
        // Контейнер и модель теста.
        let container = try makeContainer()
        let model = RootViewModel(container: container)
        container.settings.appearance = .dark
        XCTAssertEqual(model.appearance, .dark)
        container.settings.appearance = .light
        XCTAssertEqual(model.appearance, .light)
    }

    /// Появление экрана при первом запуске открывает онбординг.
    func testAppearPresentsOnboardingOnFirstLaunch() throws {
        // Контейнер и модель теста.
        let container = try makeContainer()
        let model = RootViewModel(container: container)
        model.appear()
        XCTAssertTrue(container.onboarding.present, "the first launch shows the onboarding")
    }
}
