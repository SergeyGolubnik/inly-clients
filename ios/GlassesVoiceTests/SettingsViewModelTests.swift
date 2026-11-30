//
//  SettingsViewModelTests.swift
//  Inly · Юнит-тесты: настройки
//
//  Что делает: проверяет модель листа «Настройки» — состояние удаления данных (`DeleteState`) и подпись кнопки,
//  правило доступности удаления (адрес сервера, токен владельца, идущая сессия), видимость разделов,
//  черновики секретов (ERR-0014) и разблокировку разделов разработчика.
//  Зачем: MVVM (ADR-0009) — удаление данных и правила ушли из вью в SettingsViewModel; сеть подменена фейком.
//  Связи: SettingsViewModel (+Developer), SettingsDeleteState+Display, DeviceDataErasing, AppContainer.preview.
//

import XCTest
@testable import GlassesVoice

/// Модель листа «Настройки».
@MainActor
final class SettingsViewModelTests: XCTestCase {
    /// Фейковое удаление данных: запоминает адреса, по желанию бросает ошибку.
    private final class RecordingDataEraser: DeviceDataErasing {
        /// Адреса, по которым просили удалить данные.
        private(set) var urls: [URL] = []
        /// Ошибка, которую бросить (нет — успех).
        var failure: Error?

        /// Запоминает адрес и бросает `failure`, если она задана.
        func eraseDeviceData(at baseURL: URL) async throws {
            urls.append(baseURL)
            if let failure { throw failure }
        }
    }

    /// Ошибка сервера для теста.
    private struct ServerDown: LocalizedError {
        /// Текст ошибки.
        var errorDescription: String? { "server down" }
    }

    /// Контейнер превью (без сети, Keychain и микрофона).
    private var container: AppContainer!
    /// Фейковое удаление данных.
    private var eraser: RecordingDataEraser!
    /// Идёт ли «разговор» для правила доступности.
    private var audioRunning = false

    /// Свежий контейнер и фейк перед каждым тестом.
    override func setUp() {
        super.setUp()
        container = AppContainer.preview()
        eraser = RecordingDataEraser()
        audioRunning = false
    }

    /// Модель поверх контейнера превью с фейковым удалением.
    private func makeModel() -> SettingsViewModel {
        SettingsViewModel(settings: container.settings,
                          dataEraser: eraser, isAudioRunning: { [unowned self] in self.audioRunning })
    }

    /// Удаление: idle → done, запрос ушёл на адрес сервера из настроек; подписи кнопки по состояниям.
    func testDeleteSucceedsAndTitlesFollowTheState() async throws {
        // Модель листа.
        let model = makeModel()
        XCTAssertEqual(model.deleteState, .idle)
        XCTAssertEqual(model.deleteState.buttonTitle, L10n.Settings.dataDelete)
        let url = try XCTUnwrap(container.settings.backendURL, "the default server address is set")
        await model.deleteMyData()
        XCTAssertEqual(model.deleteState, .done)
        XCTAssertEqual(eraser.urls, [url])
        XCTAssertEqual(model.deleteState.buttonTitle, L10n.Settings.dataDeleted)
        XCTAssertEqual(SettingsViewModel.DeleteState.deleting.buttonTitle, L10n.Settings.dataDeleting)
    }

    /// Ошибка сервера → `.failed` с текстом ошибки и подписью «Не удалось: …».
    func testDeleteFailureKeepsTheMessage() async {
        eraser.failure = ServerDown()
        // Модель листа.
        let model = makeModel()
        await model.deleteMyData()
        XCTAssertEqual(model.deleteState, .failed(message: "server down"))
        XCTAssertEqual(model.deleteState.buttonTitle, L10n.Settings.dataDeleteFailed("server down"))
    }

    /// Без адреса сервера удаление не начинается.
    func testDeleteWithoutServerAddressDoesNothing() async {
        container.settings.backendURLString = "not a url"
        // Модель листа.
        let model = makeModel()
        await model.deleteMyData()
        XCTAssertEqual(model.deleteState, .idle)
        XCTAssertTrue(eraser.urls.isEmpty)
    }

    /// Удалять можно только при адресе сервера, без токена владельца и без идущей сессии.
    func testDeleteAvailabilityRule() {
        // Модель листа.
        let model = makeModel()
        XCTAssertTrue(model.canDeleteData)
        audioRunning = true
        XCTAssertFalse(model.canDeleteData, "not during a conversation")
        audioRunning = false
        container.settings.updateAppToken("owner-token")
        XCTAssertFalse(model.canDeleteData, "the owner has no device record")
        container.settings.updateAppToken("")
        container.settings.backendURLString = "ftp://nowhere"
        XCTAssertFalse(model.canDeleteData, "no valid server address")
    }

    /// «Удалить» показывает подтверждение, а не удаляет сразу.
    func testDeleteAsksForConfirmationFirst() {
        // Модель листа.
        let model = makeModel()
        model.requestDeletion()
        XCTAssertTrue(model.isDeleteConfirmationPresented)
        XCTAssertTrue(eraser.urls.isEmpty)
    }

    /// Раздел «Мои данные» — адрес сервера задан (разделов «Баланс», «Ассистент» и порога микрофона нет — ADR-025).
    func testMyDataSectionShowsWithABackendURL() {
        // Модель листа.
        let model = makeModel()
        XCTAssertTrue(model.showsMyDataSection)
        container.settings.backendURLString = ""
        XCTAssertFalse(model.showsMyDataSection)
    }

    /// Черновик токена: читается при открытии, в настройки попадает только при сохранении (ERR-0014).
    func testSecretDraftsAreCommittedOnlyOnCommit() {
        container.settings.updateAppToken("old-token")
        // Модель листа.
        let model = makeModel()
        model.loadSecretDrafts()
        XCTAssertEqual(model.appTokenDraft, "old-token")
        model.appTokenDraft = "token"
        XCTAssertEqual(container.settings.appToken, "old-token", "typing does not write the Keychain")
        model.commitSecrets()
        XCTAssertEqual(container.settings.appToken, "token")
    }

    /// Разделы разработчика закрыты, пока заголовок не нажат семь раз (DEBUG).
    func testDeveloperSectionsUnlock() {
        // Модель листа.
        let model = makeModel()
        XCTAssertFalse(model.isDeveloperUnlocked)
        XCTAssertEqual(SettingsViewModel.developerUnlockTapCount, 7)
        model.unlockDeveloper()
        XCTAssertTrue(model.isDeveloperUnlocked)
    }

    /// Подпись адреса сервера следует введённому значению (разделов режима, ключа и инструкций нет — ADR-025).
    func testDeveloperBackendFooterFollowsSettings() {
        // Модель листа.
        let model = makeModel()
        model.backendURLString = "nonsense"
        XCTAssertEqual(model.backendURLFooter, L10n.Settings.backendUrlInvalid)
        model.backendURLString = ""
        XCTAssertEqual(model.backendURLFooter, L10n.Settings.backendUrlFooter)
    }
}
