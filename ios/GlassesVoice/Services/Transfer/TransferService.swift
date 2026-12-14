//
// TransferService.swift
// Inly iOS · Services · Перенос на новый телефон
//
// Что делает: перенос учётной записи и переписки по QR (C-0065, ADR-070, protocol/history-transfer.md § А).
// Новый телефон: новый ключ устройства (под замком входа, как восстановление по фразе), одноразовый ключ шифрования `e`,
// QR `inly://transfer?v=1&k&n&e`, опрос `GET /v1/auth/transfer/{nonce}`, claim, пакет `kind=transfer` → база.
// Старый: заявка, пакет переписки на ключ `e`, commit; после — копия в облаке больше не пишется.
// Зачем: сменил телефон (в том числе iPhone ↔ Android) — переписка с тобой, фраза не нужна.
// Связи: DeviceIdentity, BackendSessionClient, HistoryUploader / HistoryDownloader / HistoryReader, MessagesStore;
// пара на Kotlin — services/transfer/HttpTransferService.kt; тесты — TransferServiceTests (QR).
//

import CryptoKit
import Foundation

/// Перенос по QR.
@MainActor
final class TransferService {
    /// Клиент сервера; nil — сессии нет (превью, тесты).
    private let client: () -> BackendSessionClient?
    /// История телефона.
    private let store: () -> MessagesStore?
    /// Новый телефон получил учётную запись: ключи E2E, лента, пуши, контакты.
    private let afterReceive: () async -> Void
    /// Старый отдал учётную запись: копия в облаке больше не пишется.
    private let afterSend: () -> Void
    /// Имена контактов для пакета (ERR-0091).
    private let names: ContactNames
    /// Пауза между опросами.
    private let pause: @Sendable (UInt64) async -> Void

    /// Опрос раз в 2 с; срок QR — 10 мин; сбоев сети подряд — до 5.
    nonisolated private static let pollNanos: UInt64 = 2_000_000_000
    /// Срок QR, с.
    nonisolated private static let qrSeconds: TimeInterval = 600
    /// Сбоев сети подряд до отказа.
    nonisolated private static let maxNetworkFailures = 5

    /// Сервис на клиенте `client` и истории `store`.
    init(client: @escaping () -> BackendSessionClient?, store: @escaping () -> MessagesStore?,
         afterReceive: @escaping () async -> Void = {}, afterSend: @escaping () -> Void = {},
         names: ContactNames = ContactNames(),
         pause: @escaping @Sendable (UInt64) async -> Void = { try? await Task.sleep(nanoseconds: $0) }) {
        self.client = client
        self.store = store
        self.afterReceive = afterReceive
        self.afterSend = afterSend
        self.names = names
        self.pause = pause
    }

    // MARK: - Новый телефон

    /// Новый телефон: QR — в `onQr`, этапы — в `onStage`; true — переписка импортирована (false — учётная запись здесь,
    /// пакет не пришёл). Отмена — отменой задачи.
    func receive(onQr: @escaping @MainActor @Sendable (String) -> Void,
                 onStage: @escaping @MainActor @Sendable (TransferStage) -> Void) async throws -> Bool {
        guard let backend = client() else { throw TransferFailure.failed }
        var nonceBytes = [UInt8](repeating: 0, count: 16)
        _ = SecRandomCopyBytes(kSecRandomDefault, 16, &nonceBytes)
        let nonce = Data(nonceBytes).base64URL
        let agreement = P256.KeyAgreement.PrivateKey()
        let agreementKey = agreement.publicKey.derRepresentation.base64URL
        let pause = self.pause
        do {
            // Прежние id и токен забываются, ключ — новый; известную телефону учётную запись не удаляем (ERR-0087).
            try await backend.deviceStore.recover { [store = backend.deviceStore] in
                let publicKey = try store.publicKey()
                let qr = TransferQr(publicKey: publicKey, nonce: nonce, agreementKey: agreementKey)
                await onQr(qr.uri)
                await onStage(.waitingScan)
                try await Self.waitCommitted(backend, nonce: nonce, onStage: onStage, pause: pause)
                await onStage(.handover)
                return try await Self.claim(backend, store: store, nonce: nonce, publicKey: publicKey)
            }
        } catch let failure as TransferFailure {
            throw failure
        } catch is CancellationError {
            throw CancellationError()
        } catch {
            throw TransferFailure.network
        }
        AppLog.trace(.talk, "перенос: учётная запись на этом телефоне")
        await afterReceive()
        onStage(.importing)
        let imported = await importPackage(backend, agreement: agreement)
        onStage(.done)
        return imported
    }

    /// Опрос состояния до `committed`; отказ — просрочено, отменено, сеть.
    private nonisolated static func waitCommitted(_ backend: BackendSessionClient, nonce: String,
                                                  onStage: @escaping @MainActor @Sendable (TransferStage) -> Void,
                                                  pause: @Sendable (UInt64) async -> Void) async throws {
        let started = Date()
        var scanned = false
        var failures = 0
        while true {
            try Task.checkCancellation()
            let reply = try? await backend.transferRequest("GET", "\(BackendEndpoint.authTransfer)/\(nonce)", body: nil)
            let state = reply?.object["state"] as? String
            failures = reply == nil ? failures + 1 : 0
            if !scanned, state == "pending" || state == "committed" {
                scanned = true
                await onStage(.sending)
            }
            switch (reply?.status, state) {
            case (_, "committed"): return
            case (nil, _): if failures > maxNetworkFailures { throw TransferFailure.network }
            case (404?, _), (410?, _): throw TransferFailure.expired
            case (_, "waiting"): if Date().timeIntervalSince(started) > qrSeconds { throw TransferFailure.expired }
            case (_, "pending"): break
            default: throw TransferFailure.failed
            }
            await pause(pollNanos)
        }
    }

    /// Claim после commit: подпись ключом из QR; `transfer_pending` — ждать.
    private nonisolated static func claim(_ backend: BackendSessionClient, store: DeviceIdentity, nonce: String,
                                          publicKey: String) async throws -> (deviceID: String, token: String) {
        for _ in 0..<30 {
            let challenge = try await backend.anonymousPost(BackendEndpoint.authChallenge, body: [:])["challenge"] as? String ?? ""
            let reply = try await backend.transferRequest("POST", BackendEndpoint.authTransferClaim, body: [
                "nonce": nonce, "public_key": publicKey, "challenge": challenge, "platform": "ios",
                "signature": try store.sign(text: "inly-transfer-v1\n\(challenge)\n\(publicKey)\n\(nonce)"),
            ])
            if reply.status == 409, reply.object["code"] as? String == "transfer_pending" {
                try await Task.sleep(nanoseconds: pollNanos)
                continue
            }
            guard (200..<300).contains(reply.status), let deviceID = reply.object["device_id"] as? String, !deviceID.isEmpty,
                  let token = reply.object["token"] as? String, !token.isEmpty else {
                throw reply.status == 404 || reply.status == 410 ? TransferFailure.expired : TransferFailure.failed
            }
            return (deviceID, token)
        }
        throw TransferFailure.expired
    }

    /// Пакет `transfer` этому телефону: скачать, открыть ключом `e`, слить в базу, стереть на сервере.
    private func importPackage(_ backend: BackendSessionClient, agreement: P256.KeyAgreement.PrivateKey) async -> Bool {
        guard let messages = store(), let ready = await HistoryDownloader.pending(kind: "transfer", client: backend).first,
              let plain = await HistoryDownloader.download(ready, open: { LabelsCipher.open(privateKey: agreement, box: $0) }, client: backend)
        else {
            AppLog.trace(.talk, "перенос: переписка не импортирована")
            return false
        }
        defer { try? FileManager.default.removeItem(at: plain) }
        var refs: [FileRef] = []
        var labels: [String: String] = [:]
        var profile = ""
        var channelKeys: [String: [Int: String]] = [:]
        let files = messages.files
        let chats = HistoryReader.read(plain, files: files, refs: &refs, labels: &labels, profile: &profile, channelKeys: &channelKeys)
        messages.importHistory(chats)
        if !channelKeys.isEmpty { names.applyChannelKeys(channelKeys) }
        if !labels.isEmpty { names.apply(labels) }
        if !profile.isEmpty { names.applyProfile(profile) }
        messages.flush()
        await HistoryDownloader.delete(ready, client: backend)
        AppLog.trace(.talk, "перенос: импортировано чатов \(chats.count)")
        return true
    }

    // MARK: - Старый телефон

    /// Старый телефон: `qr` — строка сканера; этапы — в `onStage`. После успеха этот телефон вышел из учётной записи.
    func send(qr: String, onStage: @escaping @MainActor (TransferStage) -> Void) async throws {
        guard let parsed = TransferQr.parse(qr) else { throw TransferFailure.wrongQr }
        guard let backend = client(), let ownID = backend.deviceStore.deviceId, let messages = store() else { throw TransferFailure.failed }
        onStage(.sending)
        let created = try await reply { try await backend.callsRequest("POST", BackendEndpoint.accountTransfer,
                                                                          body: ["public_key": parsed.publicKey, "nonce": parsed.nonce]) }
        guard let id = created.object["transfer_id"] as? String else { throw TransferFailure.failed }
        let sent = await HistoryUploader.sendTransfer(chats: messages.archive.chats, files: messages.files, deviceID: ownID,
                                                      agreementKey: parsed.agreementKey, labels: names.read(),
                                                      profile: names.readProfile(), channelKeys: names.readChannelKeys(),
                                                      client: backend)
        guard sent else {
            _ = try? await backend.callsRequest("DELETE", "\(BackendEndpoint.accountTransfer)/\(id)", body: nil)
            throw TransferFailure.network
        }
        onStage(.handover)
        _ = try await reply { try await backend.callsRequest("POST", "\(BackendEndpoint.accountTransfer)/\(id)/commit", body: nil) }
        AppLog.trace(.talk, "перенос: учётная запись передана новому телефону")
        afterSend()
        onStage(.done)
    }

    /// После переноса по кнопке «Стереть данные на этом телефоне»: переписка и файлы вложений стёрты, устройство забыто;
    /// сервер не трогается — учётная запись теперь у нового телефона.
    func eraseThisPhone() {
        if let messages = store() {
            messages.eraseAll()
            messages.files?.removeAll()
            messages.flush()
        }
        client()?.deviceStore.forget()
        AppLog.trace(.talk, "перенос: данные на этом телефоне стёрты")
        // Как после установки (ERR-0092): настройки, Keychain, файлы; при следующем запуске — ещё раз.
        PhoneWipe.eraseAll()
    }

    /// Ответ 2xx или отказ переноса по коду.
    private func reply(_ call: () async throws -> BackendSessionClient.CallsReply) async throws -> BackendSessionClient.CallsReply {
        let reply: BackendSessionClient.CallsReply
        do {
            reply = try await call()
        } catch {
            throw TransferFailure.network
        }
        guard !(200..<300).contains(reply.status) else { return reply }
        switch reply.object["code"] as? String {
        case "transfer_expired", "transfer_invalid": throw TransferFailure.expired
        case "key_in_use": throw TransferFailure.keyInUse
        case "phone_only": throw TransferFailure.phoneOnly
        default: throw TransferFailure.failed
        }
    }
}
