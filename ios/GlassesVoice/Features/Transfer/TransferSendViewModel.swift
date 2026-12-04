//
//  TransferSendViewModel.swift
//  Inly · Перенос на новый телефон · Модель старого телефона
//
//  Что делает: ведёт старый телефон — открывает камеру, читает только код переноса, спрашивает подтверждение, отдаёт
//  учётную запись и переписку ядру переноса, показывает этапы и отказы словами, а по кнопке стирает данные этого
//  телефона; кнопка стирания после этого гаснет.
//  Зачем: C-0065, ADR-070 — после переноса токен телефона перестаёт действовать, а данные стираются решением человека
//  (сервер не трогается).
//  Связи: TransferProviding, TransferStage, TransferFailure, QRScanner, TransferSendScreen; тесты — TransferViewModelTests.
//  Аналог на Android — TransferSendViewModel.kt.
//

import Foundation
import Observation

/// Состояние и команды старого телефона.
@MainActor
@Observable
final class TransferSendViewModel {
    /// Шаг старого телефона.
    enum Step: Equatable {
        /// Пояснение и «Сканировать код» (здесь же показывается отказ).
        case intro
        /// Камера читает QR нового телефона.
        case scanning
        /// Вопрос «Перенести учётную запись?».
        case confirming
        /// Идёт отправка переписки и передача учётной записи.
        case sending
        /// Учётная запись на новом телефоне: можно стереть данные здесь.
        case sent
    }

    /// Текущий шаг.
    private(set) var step: Step = .intro
    /// Этап отправки — для строки «Старый телефон отправляет переписку».
    private(set) var stage: TransferStage = .sending
    /// Отказ переноса; nil — отказа нет.
    private(set) var failure: TransferFailure?
    /// Код из кадра, ждущий подтверждения; nil — не прочитан.
    private(set) var scannedCode: String?
    /// Доступ к камере сканера.
    private(set) var cameraAccess: QRScanner.Access = .unknown
    /// Данные на этом телефоне стёрты — кнопка больше не действует.
    private(set) var isErased = false
    /// Сканер камеры (превью показывает его сессию).
    let scanner = QRScanner()
    /// Текущая отправка: уход экрана её прерывает.
    @ObservationIgnored private(set) var transferTask: Task<Void, Never>?

    /// Откуда брать перенос.
    @ObservationIgnored private let provider: TransferProviding

    /// Модель над сервисом переноса.
    init(provider: TransferProviding) {
        self.provider = provider
    }

    /// Этап словами; nil — вопроса, готово или стирание.
    var stageText: String? {
        switch stage {
        case .sending: return L10n.Transfer.stageSending
        case .handover: return L10n.Transfer.stageHandover
        case .waitingScan, .importing, .done: return nil
        }
    }

    /// Отказ словами; nil — отказа нет.
    var failureText: String? {
        guard let failure else { return nil }
        switch failure {
        case .wrongQr: return L10n.Transfer.wrongQr
        case .expired: return L10n.Transfer.sendExpired
        case .keyInUse: return L10n.Transfer.keyInUse
        case .phoneOnly: return L10n.Transfer.phoneOnly
        case .network: return L10n.Transfer.network
        case .failed: return L10n.Transfer.failed
        }
    }

    /// «Сканировать код» / «Сканировать снова»: камера и никакого прежнего отказа.
    func startScan() {
        transferTask?.cancel()
        failure = nil
        scannedCode = nil
        step = .scanning
    }

    /// Экран сканера открылся: разрешение камеры и запуск (как в «Связанных устройствах»).
    func startScanner() async {
        scanner.onCode = { [weak self] text in self?.scanned(text) }
        #if DEBUG
        // Пульт: код из аргумента запуска — на двух телефонах камерой не навести.
        if let code = LaunchArgument.transferCode.value {
            scanned(code)
            return
        }
        #endif
        cameraAccess = await scanner.prepare()
        if cameraAccess == .granted { scanner.start() }
    }

    /// Камера больше не нужна.
    func stopScanner() {
        scanner.stop()
        cameraAccess = .unknown
    }

    /// Прочитан текст: подходит только код переноса, чужие коды молча мимо.
    func scanned(_ text: String) {
        guard step == .scanning, text.hasPrefix(Self.qrPrefix) else { return }
        // Камера гаснет: код прочитан, дальше — вопрос человеку.
        scanner.stop()
        scannedCode = text
        step = .confirming
    }

    /// «Перенести» в вопросе: отправка начинается сразу, не дожидаясь закрытия вопроса.
    func confirmTransfer() {
        guard let code = scannedCode else { return }
        scannedCode = nil
        step = .sending
        failure = nil
        transferTask = Task { await self.send(qr: code) }
    }

    /// «Отмена» в вопросе: снова к камере, прочитанный код забыт.
    func cancelConfirmation() {
        scannedCode = nil
        failure = nil
        step = .scanning
        // Камера уже настроена — её достаточно запустить заново (экран сканера не пересоздавался).
        if cameraAccess == .granted { scanner.start() }
    }

    /// Отправка по коду `qr` (тесты зовут напрямую): этапы — в `stage`.
    func send(qr: String) async {
        step = .sending
        failure = nil
        do {
            try await provider.send(qr: qr) { [weak self] next in self?.stage = next }
            step = .sent
        } catch is CancellationError {
            // Экран закрыли: показывать нечего.
        } catch {
            failure = (error as? TransferFailure) ?? .failed
            step = .intro
        }
    }

    /// «Стереть данные на этом телефоне»: сервер не трогается, кнопка после стирания гаснет.
    func erase() {
        guard step == .sent, !isErased else { return }
        provider.eraseThisPhone()
        isErased = true
    }

    /// Уход экрана: камера и отправка прерываются.
    func cancel() {
        scanner.stop()
        transferTask?.cancel()
    }

    /// Начало строки QR переноса (разбирает его `TransferQr`).
    private static let qrPrefix = "inly://transfer?"
}
