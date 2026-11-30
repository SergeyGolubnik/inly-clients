//
//  ChatPrivacyViewModelTests.swift
//  Inly · Тесты «Конфиденциальность в чатах»
//
//  Что делает: загрузка настроек с сервера, переключение меняет только своё поле, сбой сохранения возвращает прежнее
//  значение и показывает ошибку.
//  Зачем: 2.0-B, Ф9c — отчёты о прочтении и «был(а) в сети» (вопрос 26).
//  Связи: ChatPrivacyViewModel, FakeMessagesBackend, MessagePrivacy.
//

import XCTest
@testable import GlassesVoice

/// Тесты модели «Конфиденциальность в чатах».
@MainActor
final class ChatPrivacyViewModelTests: XCTestCase {
    /// Загрузка, переключение одного поля, откат при сбое.
    func testLoadToggleAndRevert() async {
        let backend = FakeMessagesBackend()
        backend.privacyState = MessagePrivacy(readReceipts: true, lastSeen: false)
        let model = ChatPrivacyViewModel(backend: backend)
        XCTAssertFalse(model.isReady)
        await model.load()
        XCTAssertTrue(model.isReady)
        XCTAssertFalse(model.lastSeen)
        XCTAssertTrue(model.readReceipts)
        await model.setReadReceipts(false)
        XCTAssertFalse(backend.privacyState.readReceipts)
        XCTAssertFalse(model.readReceipts)
        XCTAssertFalse(backend.privacyState.lastSeen, "only the sent field changes")
        backend.privacyFailure = .network("offline")
        await model.setLastSeen(true)
        XCTAssertFalse(model.lastSeen, "a failed save reverts the switch")
        XCTAssertEqual(model.errorText, L10n.Communication.settingsPrivacyFailed)
    }
}
