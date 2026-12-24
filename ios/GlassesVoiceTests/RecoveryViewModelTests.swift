//
//  RecoveryViewModelTests.swift
//  Inly · Тесты «Резервная фраза»
//
//  Что делает: проверяет создание фразы (неверное слово не уходит на сервер, три верных отправляют все 12),
//  восстановление (фраза с неверной контрольной суммой не уходит, отказы сервера дают нужные тексты, успех предлагает
//  записать новую) и состояние раздела Настроек.
//  Зачем: C-0050, ADR-069 — сервер узнаёт фразу только после проверки слов человеком, а на восстановление уходит лишь
//  верная фраза.
//  Связи: RecoveryCreateViewModel, RecoverySettingsViewModel, RecoveryRestoreViewModel, RecoveryPhrase, L10n.Recovery.
//

import XCTest
@testable import GlassesVoice

/// Тесты моделей резервной фразы.
@MainActor
final class RecoveryViewModelTests: XCTestCase {
    /// Правильная фраза теста: 12 слов с верной контрольной суммой.
    private let phrase = RecoveryPhrase.words(Data(repeating: 0, count: 16))

    /// Создание: неверное слово в проверке не зовёт `enable`, три верных — отправляют все 12 слов.
    func testCreateSendsPhraseOnlyAfterThreeRightWords() async {
        // Сервис и модель раздела.
        let provider = RecoveryFake()
        provider.phrase = phrase
        let model = RecoverySettingsViewModel(provider: provider)
        model.startCreate()
        // Поток открывается пояснением, фраза уже создана, номера проверки — три.
        let create = model.create
        XCTAssertTrue(model.isCreating)
        XCTAssertEqual(create.step, .intro)
        XCTAssertEqual(create.words, phrase)
        XCTAssertEqual(create.checkIndexes.count, 3)
        // Шаг «слова»: 12 слов сеткой.
        create.showWords()
        XCTAssertEqual(create.step, .words)
        create.showCheck()
        XCTAssertEqual(create.step, .check)
        // Одно слово неверное: сервер не тронут, сообщение есть.
        var entries = create.checkIndexes.map { phrase[$0] }
        entries[1] = "zzz"
        create.entries = entries
        await create.submit()
        XCTAssertTrue(provider.enableCalls.isEmpty)
        XCTAssertNotNil(create.message)
        XCTAssertEqual(create.step, .check)
        // Все три слова верные: фраза уходит целиком и шаг «Готово».
        create.entries = create.checkIndexes.map { phrase[$0] }
        await create.submit()
        XCTAssertEqual(provider.enableCalls, [phrase])
        XCTAssertEqual(create.step, .done)
    }

    /// Восстановление: фраза с неверной контрольной суммой не уходит на сервер.
    func testRestoreDoesNotSendBadChecksum() async {
        // Фраза из словаря с испорченной суммой: последнее слово — первое.
        var bad = phrase
        bad[RecoveryPhrase.wordCount - 1] = phrase[0]
        XCTAssertEqual(RecoveryPhrase.check(bad), .badChecksum)
        // Модель восстановления.
        let provider = RecoveryFake()
        let model = RecoveryRestoreViewModel(provider: provider)
        model.phrase = bad.joined(separator: " ")
        await model.restore()
        XCTAssertTrue(provider.recoverCalls.isEmpty)
        XCTAssertEqual(model.message, L10n.Recovery.restoreErrorChecksum)
        XCTAssertFalse(model.isDone)
    }

    /// Восстановление: не 12 слов — сообщение о количестве, сервер не тронут.
    func testRestoreRequiresTwelveWords() async {
        // Модель с пятью словами.
        let provider = RecoveryFake()
        let model = RecoveryRestoreViewModel(provider: provider)
        model.phrase = phrase.prefix(5).joined(separator: " ")
        await model.restore()
        XCTAssertTrue(provider.recoverCalls.isEmpty)
        XCTAssertEqual(model.message, L10n.Recovery.restoreErrorCount)
    }

    /// Восстановление: отказ `invalid` — «фраза не подходит или уже использована».
    func testRestoreShowsInvalidPhraseText() async {
        // Сервис отказывает: фразы нет или она погашена.
        let provider = RecoveryFake()
        provider.recoverFailure = .invalid
        let model = RecoveryRestoreViewModel(provider: provider)
        model.phrase = phrase.joined(separator: " ")
        await model.restore()
        XCTAssertEqual(model.message, L10n.Recovery.restoreErrorInvalid)
        XCTAssertFalse(model.isDone)
    }

    /// Восстановление: лимит попыток — «слишком много попыток».
    func testRestoreShowsRateLimitedText() async {
        // Сервис отказывает по лимиту.
        let provider = RecoveryFake()
        provider.recoverFailure = .rateLimited
        let model = RecoveryRestoreViewModel(provider: provider)
        model.phrase = phrase.joined(separator: " ")
        await model.restore()
        XCTAssertEqual(model.message, L10n.Recovery.restoreErrorRateLimited)
    }

    /// Восстановление: успех — слова стёрты и предложено записать новую фразу.
    func testRestoreSuccessOffersNewPhrase() async {
        // Верная фраза уходит на сервер.
        let provider = RecoveryFake()
        let model = RecoveryRestoreViewModel(provider: provider)
        model.phrase = phrase.joined(separator: " ")
        await model.restore()
        XCTAssertEqual(provider.recoverCalls, [phrase])
        XCTAssertTrue(model.isDone)
        XCTAssertEqual(model.phrase, "")
        XCTAssertNil(model.message)
    }

    /// Фраза из письма: заглавные, запятая и перевод строки не мешают.
    func testRestoreAcceptsPastedSeparators() async {
        let provider = RecoveryFake()
        let model = RecoveryRestoreViewModel(provider: provider)
        model.phrase = " " + phrase[0].uppercased() + ", " + phrase.dropFirst().joined(separator: " \n") + " "
        await model.restore()
        XCTAssertEqual(provider.recoverCalls, [phrase])
        XCTAssertTrue(model.isDone)
    }

    /// Раздел Настроек: включённая фраза показывает дату, «Выключить» выключает её на сервере.
    func testSettingsLoadsAndDisables() async {
        // Сервис с созданной фразой.
        let provider = RecoveryFake()
        provider.state = RecoveryStatus(enabled: true, createdAt: Date(timeIntervalSince1970: 1_776_000_000))
        let model = RecoverySettingsViewModel(provider: provider)
        await model.load()
        XCTAssertTrue(model.isEnabled)
        XCTAssertNotEqual(model.statusText, L10n.Recovery.settingsStatusNone)
        await model.disable()
        XCTAssertEqual(provider.disableCalls, 1)
        XCTAssertFalse(model.isEnabled)
        XCTAssertEqual(model.statusText, L10n.Recovery.settingsStatusNone)
    }
}

/// Резервная фраза без сервера: запоминает вызовы и отдаёт заданные ответы.
@MainActor
private final class RecoveryFake: RecoveryProviding {
    /// Фраза, которую выдаёт `newPhrase()`.
    var phrase: [String] = []
    /// Состояние фразы для `status()`.
    var state = RecoveryStatus(enabled: false, createdAt: nil)
    /// Отказ `status()`.
    var statusFailure: RecoveryFailure?
    /// Отказ `enable(words:)`.
    var enableFailure: RecoveryFailure?
    /// Отказ `recover(words:)`.
    var recoverFailure: RecoveryFailure?
    /// Фразы, ушедшие в `enable(words:)`.
    var enableCalls: [[String]] = []
    /// Сколько раз звали `disable()`.
    var disableCalls = 0
    /// Фразы, ушедшие в `recover(words:)`.
    var recoverCalls: [[String]] = []

    /// Новая фраза теста.
    func newPhrase() -> [String] { phrase }

    /// Состояние или заданный отказ.
    func status() async throws -> RecoveryStatus {
        if let statusFailure { throw statusFailure }
        return state
    }

    /// Запоминает фразу или отдаёт отказ.
    func enable(words: [String]) async throws {
        if let enableFailure { throw enableFailure }
        enableCalls.append(words)
        state = RecoveryStatus(enabled: true, createdAt: Date(timeIntervalSince1970: 1_776_000_000))
    }

    /// Выключает фразу.
    func disable() async throws {
        disableCalls += 1
        state = RecoveryStatus(enabled: false, createdAt: nil)
    }

    /// Запоминает восстановление или отдаёт отказ.
    func recover(words: [String]) async throws {
        if let recoverFailure { throw recoverFailure }
        recoverCalls.append(words)
        state = RecoveryStatus(enabled: false, createdAt: nil)
    }
}
