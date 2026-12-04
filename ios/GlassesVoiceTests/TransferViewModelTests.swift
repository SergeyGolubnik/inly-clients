//
//  TransferViewModelTests.swift
//  Inly · Тесты «Перенос на новый телефон»
//
//  Что делает: проверяет модели переноса по QR — QR из приёма попадает в состояние, этапы доходят, просроченный код
//  показывает свой текст и повтор снова зовёт приём; отправитель пропускает чужой QR, подтверждение отправляет строку
//  сканера, просроченный код даёт свой текст, а стирание зовёт сервис ровно один раз.
//  Зачем: C-0065, ADR-070 — экраны переноса ведут учётную запись между телефонами; ошибки и этапы — часть контракта.
//  Связи: TransferReceiveViewModel, TransferSendViewModel, L10n.Transfer.
//

import XCTest
@testable import GlassesVoice

/// Тесты моделей переноса по QR.
@MainActor
final class TransferViewModelTests: XCTestCase {
    /// Код переноса теста.
    private let qr = "inly://transfer?v=1&k=AAAA&n=AAAA&e=AAAA"

    /// Новый телефон: QR из приёма — в состоянии, переписка пришла, шаг «Готово».
    func testReceiveShowsQrAndImportsHistory() async {
        // Перенос без сервера.
        let transfer = FakeTransfer()
        transfer.qr = qr
        let model = TransferReceiveViewModel(provider: transfer)
        await model.run()
        XCTAssertEqual(model.qr, qr)
        XCTAssertEqual(model.historyImported, true)
        XCTAssertEqual(model.stage, .done)
        XCTAssertTrue(model.isDone)
        XCTAssertEqual(transfer.receiveCalls, 1)
    }

    /// Новый телефон: учётная запись без переписки — тоже успех, но текст «переписка не пришла».
    func testReceiveWithoutHistoryIsStillDone() async {
        // Приём без пакета переписки.
        let transfer = FakeTransfer()
        transfer.receiveResult = false
        let model = TransferReceiveViewModel(provider: transfer)
        await model.run()
        XCTAssertEqual(model.historyImported, false)
        XCTAssertTrue(model.isDone)
        XCTAssertEqual(model.stage, .done)
    }

    /// Новый телефон: этапы доходят до состояния, отказ на этапе оставляет его и даёт свой текст.
    func testReceiveStagesReachState() async {
        // Отказ по сети на этапе передачи учётной записи.
        let transfer = FakeTransfer()
        transfer.stages = [.sending, .handover]
        transfer.receiveFailure = .network
        let model = TransferReceiveViewModel(provider: transfer)
        await model.run()
        XCTAssertEqual(model.stage, .handover)
        XCTAssertEqual(model.failure, .network)
        XCTAssertEqual(model.failureText, L10n.Transfer.network)
        XCTAssertNil(model.historyImported)
    }

    /// Новый телефон: просроченный код — свой текст, «Показать новый код» снова зовёт приём.
    func testExpiredShowsOwnTextAndRetryCallsReceiveAgain() async {
        // Первый заход — код устарел.
        let transfer = FakeTransfer()
        transfer.receiveFailure = .expired
        let model = TransferReceiveViewModel(provider: transfer)
        await model.run()
        XCTAssertEqual(model.failure, .expired)
        XCTAssertEqual(model.failureText, L10n.Transfer.expired)
        // «Показать новый код»: второй заход к сервису.
        transfer.receiveFailure = nil
        await model.run()
        XCTAssertEqual(transfer.receiveCalls, 2)
        XCTAssertNil(model.failure)
        XCTAssertEqual(model.stage, .done)
    }

    /// Старый телефон: чужой QR молча пропускается, отправка не начинается.
    func testSendIgnoresForeignQr() {
        // Камера прочитала чужой код.
        let transfer = FakeTransfer()
        let model = TransferSendViewModel(provider: transfer)
        model.startScan()
        model.scanned("https://inly.chat/c/7K2M9QXA")
        XCTAssertEqual(model.step, .scanning)
        XCTAssertNil(model.scannedCode)
        XCTAssertTrue(transfer.sendCalls.isEmpty)
    }

    /// Старый телефон: подтверждение отправляет строку сканера и заканчивается «Перенесено».
    func testConfirmationSendsScannedCode() async {
        // Камера прочитала код переноса.
        let transfer = FakeTransfer()
        let model = TransferSendViewModel(provider: transfer)
        model.startScan()
        model.scanned(qr)
        XCTAssertEqual(model.step, .confirming)
        XCTAssertEqual(model.scannedCode, qr)
        model.confirmTransfer()
        XCTAssertEqual(model.step, .sending)
        await model.transferTask?.value
        XCTAssertEqual(transfer.sendCalls, [qr])
        XCTAssertEqual(model.step, .sent)
    }

    /// Старый телефон: просроченный код — свой текст и возврат к пояснению.
    func testSendExpiredHasOwnText() async {
        // Сервис отказывает по сроку кода.
        let transfer = FakeTransfer()
        transfer.sendFailure = .expired
        let model = TransferSendViewModel(provider: transfer)
        await model.send(qr: qr)
        XCTAssertEqual(model.failure, .expired)
        XCTAssertEqual(model.failureText, L10n.Transfer.sendExpired)
        XCTAssertEqual(model.step, .intro)
    }

    /// Старый телефон: «Стереть данные» зовёт сервис ровно один раз, кнопка после этого гаснет.
    func testEraseCallsProviderOnce() async {
        // Перенос уже закончился.
        let transfer = FakeTransfer()
        let model = TransferSendViewModel(provider: transfer)
        await model.send(qr: qr)
        XCTAssertEqual(model.step, .sent)
        model.erase()
        XCTAssertEqual(transfer.eraseCalls, 1)
        XCTAssertTrue(model.isErased)
        model.erase()
        XCTAssertEqual(transfer.eraseCalls, 1)
    }
}

/// Перенос без сервера: запоминает вызовы и отдаёт заданные ответы.
@MainActor
private final class FakeTransfer: TransferProviding {
    /// Код, который новый телефон отдаёт в `onQr`.
    var qr = "inly://transfer?v=1&k=AAAA&n=AAAA&e=AAAA"
    /// Этапы, которые приём отдаёт после QR.
    var stages: [TransferStage] = []
    /// Пришла ли переписка по итогу приёма.
    var receiveResult = true
    /// Отказ приёма.
    var receiveFailure: TransferFailure?
    /// Отказ отправки.
    var sendFailure: TransferFailure?
    /// Сколько раз звали приём.
    var receiveCalls = 0
    /// Коды, ушедшие в отправку.
    var sendCalls: [String] = []
    /// Сколько раз стирали данные телефона.
    var eraseCalls = 0

    /// QR, этапы и заданный итог или отказ.
    func receive(onQr: @escaping @MainActor @Sendable (String) -> Void,
                 onStage: @escaping @MainActor @Sendable (TransferStage) -> Void) async throws -> Bool {
        receiveCalls += 1
        onQr(qr)
        onStage(.waitingScan)
        for stage in stages {
            onStage(stage)
        }
        if let receiveFailure { throw receiveFailure }
        return receiveResult
    }

    /// Этапы отправки и заданный отказ.
    func send(qr: String, onStage: @escaping @MainActor (TransferStage) -> Void) async throws {
        onStage(.sending)
        sendCalls.append(qr)
        if let sendFailure { throw sendFailure }
        onStage(.handover)
    }

    /// Запоминает стирание.
    func eraseThisPhone() {
        eraseCalls += 1
    }
}
