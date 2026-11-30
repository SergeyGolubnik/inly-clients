//
//  InviteListViewModelTests.swift
//  Inly · Тесты «Приглашения»
//
//  Что делает: список «Мои приглашения» без сети — загрузка при каждом открытии, пустое состояние, ошибка и «Повторить»,
//  отзыв убирает строку, отказ от отзыва строку оставляет.
//  Зачем: лишний код отзывают до истечения 72 часов (H-0006); проверка без сервера (ADR-0009).
//  Связи: InviteListViewModel, CommunicationService, FakeCommunicationBackend, ActiveInvite.
//

import XCTest
@testable import GlassesVoice

/// Тесты списка действующих приглашений.
@MainActor
final class InviteListViewModelTests: XCTestCase {
    /// Сервер «Общения».
    private var backend: FakeCommunicationBackend!
    /// Сервис «Общения».
    private var service: CommunicationService!
    /// Модель списка.
    private var model: InviteListViewModel!
    /// Коды, о которых модель сообщила листу «Мой QR».
    private var revoked: [String] = []
    /// Имя набора настроек.
    private let suite = "InviteListViewModelTests"

    /// Свежие фейки и модель.
    override func setUp() async throws {
        backend = FakeCommunicationBackend()
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        service = CommunicationService(backend: backend, store: ContactsStore(defaults: defaults))
        revoked = []
        model = InviteListViewModel(service: service) { [weak self] code in self?.revoked.append(code) }
    }

    /// Приглашение для теста.
    private func invite(_ code: String, label: String? = nil) -> ActiveInvite {
        ActiveInvite(code: code,
                     displayCode: "\(code.prefix(4))-\(code.suffix(4))",
                     url: URL(string: "https://inly.chat/c/\(code)")!,
                     createdAt: Date(timeIntervalSince1970: 1_700_000_000),
                     expiresAt: Date(timeIntervalSince1970: 1_700_259_200),
                     label: label)
    }

    /// Загрузка отдаёт строки; при каждом открытии список спрашивается заново.
    func testLoadTakesFreshRowsEveryOpening() async {
        backend.invitesList = [invite("7K2M9QXA", label: "Anya")]
        await model.onAppear()
        XCTAssertEqual(model.items.map(\.code), ["7K2M9QXA"])
        XCTAssertNil(model.errorText, "no error on success")
        XCTAssertFalse(model.isLoading)
        XCTAssertTrue(model.hasLoaded)

        backend.invitesList = [invite("7K2M9QXA"), invite("4PNB7TCD")]
        await model.onAppear()
        XCTAssertEqual(model.items.map(\.code), ["7K2M9QXA", "4PNB7TCD"], "each opening loads the list again")
        XCTAssertEqual(backend.calls.filter { $0 == "invites" }.count, 2)
    }

    /// Пусто: загрузка прошла, действующих кодов нет.
    func testEmptyAfterLoad() async {
        backend.invitesList = []
        await model.onAppear()
        XCTAssertTrue(model.items.isEmpty)
        XCTAssertTrue(model.isEmpty)
    }

    /// Ошибка загрузки — текст и «Повторить» ведут к списку.
    func testErrorThenRetry() async {
        backend.failure = .network("offline")
        await model.onAppear()
        XCTAssertNotNil(model.errorText)
        XCTAssertTrue(model.items.isEmpty)
        XCTAssertFalse(model.isEmpty, "no empty state while the list failed")

        backend.failure = nil
        backend.invitesList = [invite("7K2M9QXA")]
        await model.load()
        XCTAssertNil(model.errorText)
        XCTAssertEqual(model.items.map(\.code), ["7K2M9QXA"])
    }

    /// Отзыв: код уходит на сервер, строка исчезает, «Мой QR» узнаёт о коде.
    func testRevokeRemovesRow() async {
        backend.invitesList = [invite("7K2M9QXA"), invite("4PNB7TCD")]
        await model.onAppear()

        model.askRevoke(model.items[0])
        XCTAssertEqual(model.confirmRevoke, "7K2M9QXA", "confirmation asks about the tapped code")

        await model.revokeConfirmed()
        XCTAssertEqual(model.items.map(\.code), ["4PNB7TCD"], "the revoked row is gone")
        XCTAssertNil(model.confirmRevoke)
        XCTAssertNil(model.errorText)
        XCTAssertEqual(revoked, ["7K2M9QXA"], "My QR is told which code died")
        XCTAssertTrue(backend.calls.contains("revoke 7K2M9QXA"))
    }

    /// Диалог закрылся (биндинг обнулил выбор) раньше, чем сработала кнопка: код из диалога всё равно отзывается.
    func testRevokeByCodeAfterDialogClosed() async {
        backend.invitesList = [invite("7K2M9QXA"), invite("4PNB7TCD")]
        await model.onAppear()
        model.askRevoke(model.items[0])
        model.cancelRevoke()

        await model.revoke(code: "7K2M9QXA")
        XCTAssertEqual(model.items.map(\.code), ["4PNB7TCD"])
        XCTAssertTrue(backend.calls.contains("revoke 7K2M9QXA"))
    }

    /// От подтверждения отказались — строка остаётся, сервер не трогали.
    func testCancelKeepsRow() async {
        backend.invitesList = [invite("7K2M9QXA")]
        await model.onAppear()

        model.askRevoke(model.items[0])
        model.cancelRevoke()
        XCTAssertNil(model.confirmRevoke)
        XCTAssertEqual(model.items.map(\.code), ["7K2M9QXA"])
        XCTAssertFalse(backend.calls.contains { $0.hasPrefix("revoke") }, "nothing was revoked")
        XCTAssertTrue(revoked.isEmpty)
    }

    /// Сервер отказал в отзыве — строка остаётся, ошибка на экран.
    func testRevokeFailureKeepsRow() async {
        backend.invitesList = [invite("7K2M9QXA"), invite("4PNB7TCD")]
        await model.onAppear()

        backend.failure = .server(code: "not_found", status: 404)
        model.askRevoke(model.items[0])
        await model.revokeConfirmed()
        XCTAssertEqual(model.items.count, 2, "the row stays when the server refuses")
        XCTAssertNotNil(model.errorText)
        XCTAssertTrue(revoked.isEmpty, "My QR keeps its own code")
    }

}
