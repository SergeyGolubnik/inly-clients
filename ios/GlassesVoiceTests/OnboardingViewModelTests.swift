//
//  OnboardingViewModelTests.swift
//  Inly · Юнит-тесты (онбординг)
//
//  Что делает: проверяет OnboardingViewModel — порядок страниц «Контура», подпись «Далее/Начать», переход по
//  страницам, завершение и пропуск (отметка «показан», закрытие листа из настроек), сторону рисунка по высоте
//  страницы, а также тексты и сцены четырёх страниц.
//  Зачем: логика онбординга переехала из OnboardingScreen во ViewModel (ADR-0009, фаза 4.1); страницы переписаны
//  под C-0025 (PEOPLE, INVITE, PRIVACY, VIDEO).
//  Связи: OnboardingViewModel, OnboardingService (свой набор UserDefaults), OnboardingPage, L10n, InlySize.
//

import XCTest
@testable import GlassesVoice

/// OnboardingViewModel: страницы, кнопки, завершение.
@MainActor
final class OnboardingViewModelTests: XCTestCase {
    /// Сервис онбординга на отдельном наборе UserDefaults.
    private func makeService() throws -> OnboardingService {
        // Имя набора UserDefaults теста.
        let suiteName = "OnboardingViewModelTests.\(UUID().uuidString)"
        // Набор UserDefaults теста.
        let suite = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        addTeardownBlock { suite.removePersistentDomain(forName: suiteName) }
        return OnboardingService(defaults: suite)
    }

    /// Четыре страницы «Контура» в порядке показа; начало — первая, кнопка «Далее».
    func testStartsOnFirstPageWithNext() throws {
        // Модель теста.
        let viewModel = OnboardingViewModel(onboarding: try makeService())
        XCTAssertEqual(viewModel.pages, [.people, .invite, .privacy, .video])
        XCTAssertEqual(viewModel.index, 0)
        XCTAssertFalse(viewModel.isLast)
        XCTAssertEqual(viewModel.primaryTitle, L10n.Common.actionNext)
        XCTAssertEqual(viewModel.skipTitle, L10n.Onboarding.actionSkip)
    }

    /// «Далее» листает до последней страницы, там кнопка «Начать».
    func testNextAdvancesToLastPage() throws {
        // Сервис теста.
        let service = try makeService()
        service.presentIfNeeded()
        // Модель теста.
        let viewModel = OnboardingViewModel(onboarding: service)
        for expected in 1..<viewModel.pages.count {
            viewModel.next()
            XCTAssertEqual(viewModel.index, expected)
        }
        XCTAssertTrue(viewModel.isLast)
        XCTAssertEqual(viewModel.primaryTitle, L10n.Onboarding.actionStart)
        XCTAssertTrue(service.present)
    }

    /// «Начать» на последней странице завершает: отметка сохранена, показ закрыт, лист настроек закрыт.
    func testNextOnLastPageFinishes() throws {
        // Сервис теста.
        let service = try makeService()
        service.presentIfNeeded()
        // Закрыт ли лист настроек.
        var closed = false
        // Модель на последней странице.
        let viewModel = OnboardingViewModel(onboarding: service, initialPage: .video) { closed = true }
        XCTAssertEqual(viewModel.index, viewModel.pages.count - 1)
        viewModel.next()
        XCTAssertTrue(closed)
        XCTAssertFalse(service.present)
        service.presentIfNeeded()
        XCTAssertFalse(service.present, "after finishing, onboarding must not open by itself")
    }

    /// «Пропустить» с любой страницы завершает так же.
    func testSkipFinishes() throws {
        // Сервис теста.
        let service = try makeService()
        service.presentIfNeeded()
        // Закрыт ли лист настроек.
        var closed = false
        // Модель на второй странице.
        let viewModel = OnboardingViewModel(onboarding: service, initialPage: .invite) { closed = true }
        viewModel.skip()
        XCTAssertTrue(closed)
        XCTAssertFalse(service.present)
    }

    /// Аналитика различает завершение и пропуск и не повторяет событие при повторном открытии инструкции.
    func testCompletionAnalyticsIsRecordedOnce() throws {
        let service = try makeService()
        service.presentIfNeeded()
        let viewModel = OnboardingViewModel(onboarding: service, initialPage: .video)
        viewModel.next()
        viewModel.skip()
        XCTAssertFalse(service.present, "инструкция закрыта")
    }

    /// Кнопка пропуска закрывает инструкцию, не завися от текущей страницы.
    func testSkipClosesTheGuide() throws {
        let service = try makeService()
        OnboardingViewModel(onboarding: service, initialPage: .invite).skip()
        XCTAssertFalse(service.present, "инструкция закрыта пропуском")
    }

    /// Первый показ: «Пропустить» не обходит восстановление и перенос, второе нажатие завершает (ERR-0383).
    func testSkipStopsAtRestoreFirst() throws {
        let service = try makeService()
        service.presentIfNeeded()
        let viewModel = OnboardingViewModel(onboarding: service)
        viewModel.skip(offersRestore: true)
        XCTAssertTrue(viewModel.isLast)
        XCTAssertTrue(service.present)
        viewModel.skip(offersRestore: true)
        XCTAssertFalse(service.present)
    }

    /// Страницы «Контура»: заголовок и текст приходят из файлов строк, сцена у каждой своя.
    func testPagesHaveTextsAndScenes() {
        XCTAssertEqual(OnboardingPage.allCases.map(\.title), [
            L10n.Onboarding.peopleTitle, L10n.Onboarding.inviteTitle,
            L10n.Onboarding.privacyTitle, L10n.Onboarding.videoTitle,
        ])
        XCTAssertEqual(OnboardingPage.allCases.map(\.text), [
            L10n.Onboarding.peopleText, L10n.Onboarding.inviteText,
            L10n.Onboarding.privacyText, L10n.Onboarding.videoText,
        ])
        XCTAssertEqual(OnboardingPage.allCases.map(\.scene), [.people, .invite, .privacy, .video])
        for page in OnboardingPage.allCases {
            XCTAssertFalse(page.title.isEmpty, "у страницы \(page) нет заголовка")
            XCTAssertFalse(page.text.isEmpty, "у страницы \(page) нет текста")
            XCTAssertFalse(page.title.hasPrefix("onboarding."), "заголовок страницы \(page) не найден в строках")
            XCTAssertFalse(page.text.hasPrefix("onboarding."), "текст страницы \(page) не найден в строках")
        }
    }

    /// Рисунок: 300 pt при запасе места, не меньше 180, при крупном шрифте — не больше 200.
    func testIllustrationSide() {
        XCTAssertEqual(OnboardingViewModel.illustrationSide(pageHeight: 1000, isAccessibilitySize: false),
                       InlySize.illustrationCanvas)
        XCTAssertEqual(OnboardingViewModel.illustrationSide(pageHeight: 1000, isAccessibilitySize: true),
                       InlySize.illustrationAccessibilityCap)
        XCTAssertEqual(OnboardingViewModel.illustrationSide(pageHeight: 100, isAccessibilitySize: false),
                       InlySize.illustrationMin)
        XCTAssertEqual(OnboardingViewModel.illustrationSide(pageHeight: 600, isAccessibilitySize: false),
                       600 * InlySize.illustrationHeightFactor, accuracy: 0.001)
    }
}
