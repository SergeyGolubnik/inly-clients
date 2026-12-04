//
//  TransferReceiveViewModel.swift
//  Inly · Перенос на новый телефон · Модель нового телефона
//
//  Что делает: запускает показ QR и ожидание старого телефона ядром переноса, выводит QR и этапы в состояние,
//  отказ переводит в «код устарел» или «не удалось», повтор и новый QR запускают ожидание заново.
//  Зачем: C-0065, ADR-070 — новый телефон сам показывает код и принимает учётную запись с перепиской; экран только
//  рисует (MVVM, ADR-0009).
//  Связи: TransferProviding, TransferStage, TransferFailure, TransferReceiveScreen; тесты — TransferViewModelTests.
//  Аналог на Android — TransferReceiveViewModel.kt.
//

import Foundation
import Observation

/// Состояние и команды нового телефона.
@MainActor
@Observable
final class TransferReceiveViewModel {
    /// Код переноса для показа; nil — ещё не получен.
    private(set) var qr: String?
    /// Этап переноса.
    private(set) var stage: TransferStage = .waitingScan
    /// Отказ переноса; nil — идёт или готово.
    private(set) var failure: TransferFailure?
    /// Переписка пришла (true) или учётная запись без неё (false); nil — ещё идёт.
    private(set) var historyImported: Bool?

    /// Откуда брать перенос.
    @ObservationIgnored private let provider: TransferProviding
    /// Текущее ожидание: «Отмена» и уход экрана его прерывают.
    @ObservationIgnored private var task: Task<Void, Never>?

    /// Модель над сервисом переноса.
    init(provider: TransferProviding) {
        self.provider = provider
    }

    /// Готово: учётная запись (и переписка) уже на этом телефоне.
    var isDone: Bool { historyImported != nil }

    /// Идёт приём: QR считан, идёт передача или сохранение.
    var isMoving: Bool { !isDone && failure == nil && stage != .waitingScan }

    /// Этап словами; nil — ждём сканирования или уже готово.
    var stageText: String? {
        switch stage {
        case .sending: return L10n.Transfer.stageSending
        case .handover: return L10n.Transfer.stageHandover
        case .importing: return L10n.Transfer.stageImporting
        case .waitingScan, .done: return nil
        }
    }

    /// Отказ словами; nil — отказа нет.
    var failureText: String? {
        guard let failure else { return nil }
        switch failure {
        case .expired: return L10n.Transfer.expired
        case .wrongQr: return L10n.Transfer.wrongQr
        case .keyInUse: return L10n.Transfer.keyInUse
        case .phoneOnly: return L10n.Transfer.phoneOnly
        case .network: return L10n.Transfer.network
        case .failed: return L10n.Transfer.failed
        }
    }

    /// Начать приём: появление экрана, «Показать новый код», «Повторить».
    func start() {
        task?.cancel()
        task = Task { await self.run() }
    }

    /// «Отмена» и уход экрана: ожидание прерывается.
    func cancel() {
        task?.cancel()
        task = nil
    }

    /// Приём целиком: состояние сбрасывается, QR и этапы — в свойства (тесты зовут напрямую).
    func run() async {
        qr = nil
        stage = .waitingScan
        failure = nil
        historyImported = nil
        do {
            let imported = try await provider.receive(
                onQr: { [weak self] code in self?.qr = code },
                onStage: { [weak self] next in self?.stage = next })
            historyImported = imported
            stage = .done
        } catch is CancellationError {
            // Экран закрыли или нажали «Отмена»: показывать нечего.
        } catch {
            failure = (error as? TransferFailure) ?? .failed
        }
    }
}
