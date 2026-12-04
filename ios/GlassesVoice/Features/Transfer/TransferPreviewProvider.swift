//
//  TransferPreviewProvider.swift
//  Inly · Перенос на новый телефон · Превью
//
//  Что делает: подменяет перенос в превью — QR и этапы без сервера, заданный итог (ждём, готово или код устарел).
//  Зачем: превью экранов C-0065 не ходят в сеть (ADR-0009), а модели принимают любой `TransferProviding`.
//  Связи: TransferProviding, превью TransferReceiveScreen и TransferSendScreen.
//

#if DEBUG
import Foundation

/// Перенос для превью.
@MainActor
struct TransferPreviewProvider: TransferProviding {
    /// Что делает приём: ждёт сканирования, сразу готово или отказ по сроку кода.
    enum Mode {
        /// Показывает QR и ждёт старого телефона (как в жизни, но без сети).
        case waiting
        /// Учётная запись и переписка сразу на месте.
        case done
        /// Код устарел.
        case expired
    }

    /// Итог приёма в превью.
    var mode: Mode = .waiting

    /// Код переноса превью.
    private static let qr = "inly://transfer?v=1&k=AAAA&n=AAAAAAAAAAAAAAAAAAAAAA&e=AAAA"

    /// QR, этап ожидания и заданный итог.
    func receive(onQr: @escaping @MainActor @Sendable (String) -> Void,
                 onStage: @escaping @MainActor @Sendable (TransferStage) -> Void) async throws -> Bool {
        onQr(Self.qr)
        onStage(.waitingScan)
        switch mode {
        case .waiting:
            // Ждём «старого телефона»: превью живёт, пока открыто.
            try await Task.sleep(nanoseconds: 3_600_000_000_000)
            return true
        case .done:
            onStage(.importing)
            return true
        case .expired:
            throw TransferFailure.expired
        }
    }

    /// Этапы отправки без сервера.
    func send(qr: String, onStage: @escaping @MainActor (TransferStage) -> Void) async throws {
        onStage(.sending)
        onStage(.handover)
    }

    /// Стирание в превью ничего не делает.
    func eraseThisPhone() {}
}
#endif
