//
//  ChatScheduleViewModelTests.swift
//  Inly · Тесты «Общения»
//
//  Что делает: отложенная отправка на экране контакта (C-0069, ADR-076) — время выбрано в листе и сообщение ушло
//  с `deliverAt`; отложенное не стоит в ленте, а собрано в списке «Запланировано»; «Отправить сейчас» переносит на `nil`;
//  время ближе минуты не отправляется — уведомление, поле не тронуто.
//  Зачем: сервер отправляет отложенное сам, поэтому клиенту важно ровно передать время и не показать его в ленте раньше
//  срока; проверяется без сети (ADR-0009).
//  Связи: ContactChatViewModel(+Messages), MessagesService, FakeMessagesBackend, ContactChatViewModelTests (образец).
//

import XCTest
@testable import GlassesVoice

/// Тесты отложенной отправки на экране контакта.
@MainActor
final class ChatScheduleViewModelTests: XCTestCase {
    /// Сервер «Общения».
    private var communication: FakeCommunicationBackend!
    /// Сервис «Общения».
    private var service: CommunicationService!
    /// Имя набора настроек.
    private let suite = "ChatScheduleViewModelTests"

    /// Контакт «Анна» — переписка с ней.
    override func setUp() async throws {
        communication = FakeCommunicationBackend()
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        service = CommunicationService(backend: communication, store: ContactsStore(defaults: defaults))
        service.store.setLabel("Anna Petrova", for: "c1")
        communication.contactsList = [ContactRecord(id: "c1")]
    }

    /// Модель чата с сервисом сообщений поверх фейка сервера.
    private func chatModel(backend: FakeMessagesBackend) -> (ContactChatViewModel, MessagesService) {
        let messages = MessagesService(backend: backend, store: MessagesStore(fileURL: nil, files: nil))
        let model = ContactChatViewModel(contactID: "c1", service: service, messages: messages, copyToPasteboard: { _ in })
        return (model, messages)
    }

    /// (а) Время выбрано в листе: сообщение ушло с `deliverAt`, поле очищено, лист закрыт.
    func testSchedulePickSendsWithDeliverAt() async throws {
        let backend = FakeMessagesBackend()
        let (model, _) = chatModel(backend: backend)
        await model.onAppear()
        // Время отправки: через час.
        let at = Date().addingTimeInterval(3_600)
        model.composerText = "Happy birthday!"
        model.sendLater()
        XCTAssertTrue(model.scheduleSheet, "долгое нажатие «Отправить» открывает лист времени")
        await model.schedulePick(at)
        let sent = try XCTUnwrap(backend.sent.last, "сообщение ушло на сервер сразу")
        XCTAssertEqual(try XCTUnwrap(sent.deliverAt).timeIntervalSince1970, at.timeIntervalSince1970, accuracy: 1)
        XCTAssertEqual(sent.text, "Happy birthday!")
        XCTAssertEqual(model.composerText, "", "поле очищается как при обычной отправке")
        XCTAssertFalse(model.scheduleSheet, "лист времени закрыт")
    }

    /// (б) Отложенное не стоит в ленте, а собрано в `scheduled`.
    func testScheduledIsNotInTimeline() async {
        let backend = FakeMessagesBackend()
        let (model, _) = chatModel(backend: backend)
        await model.onAppear()
        model.composerText = "Remind me in the morning"
        await model.schedulePick(Date().addingTimeInterval(3_600))
        XCTAssertEqual(model.scheduled.count, 1, "отложенное — в списке «Запланировано»")
        XCTAssertEqual(model.scheduled.first?.text, "Remind me in the morning")
        XCTAssertTrue(model.entries.isEmpty, "в ленте отложенного нет — ни пузыря, ни разделителя дня")
    }

    /// (д) Удалённое до отправки собеседнику не уходило: в ленте нет даже «Сообщение удалено», в списке — тоже.
    func testDeletedScheduledIsNowhere() async {
        let backend = FakeMessagesBackend()
        let (model, _) = chatModel(backend: backend)
        await model.onAppear()
        model.composerText = "Cancel me"
        await model.schedulePick(Date().addingTimeInterval(3_600))
        let id = try? XCTUnwrap(model.scheduled.first?.id)
        await model.deleteScheduled(id ?? "")
        XCTAssertTrue(model.scheduled.isEmpty, "удалённое пропало из списка")
        XCTAssertTrue(model.entries.isEmpty, "в ленте удалённого до отправки нет")
    }

    /// (в) «Отправить сейчас»: перенос на `nil` — сервер доставит сообщение сразу.
    func testSendScheduledNow() async throws {
        let backend = FakeMessagesBackend()
        let (model, _) = chatModel(backend: backend)
        await model.onAppear()
        model.composerText = "Congrats!"
        await model.schedulePick(Date().addingTimeInterval(3_600))
        let id = try XCTUnwrap(model.scheduled.first?.id)
        await model.sendScheduledNow(id)
        XCTAssertEqual(backend.schedules.count, 1, "перенос ушёл на сервер")
        XCTAssertEqual(backend.schedules.last?.id, id)
        XCTAssertNil(backend.schedules.last?.deliverAt, "«сейчас» — без времени отправки")
        XCTAssertTrue(model.scheduled.isEmpty, "после «сейчас» отложенного в списке нет")
    }

    /// (г) Время ближе минуты сервер не принимает: сообщение не отправлено, уведомление, поле на месте.
    func testTooSoonIsNotSent() async {
        let backend = FakeMessagesBackend()
        let (model, _) = chatModel(backend: backend)
        await model.onAppear()
        model.composerText = "Too soon"
        await model.schedulePick(Date().addingTimeInterval(30))
        XCTAssertTrue(backend.sent.isEmpty, "ближе минуты — не отправляем")
        XCTAssertEqual(model.notice, L10n.Chat.scheduleBadTime)
        XCTAssertEqual(model.composerText, "Too soon", "поле не очищено — можно выбрать другое время")
        XCTAssertTrue(model.scheduled.isEmpty)
    }
}
