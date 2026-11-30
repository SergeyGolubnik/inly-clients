//
// LinkedDevicesService.swift
// Inly iOS · Services · Устройства
//
// Что делает: связанные устройства учётной записи (C-0040, ADR-055): список `GET /v1/devices`, привязка по QR
// `POST /v1/devices/link`, отвязка `DELETE /v1/devices/{id}`; телефон шлёт привязанным метки контактов (`labels_sync`).
// Зачем: компьютер входит в Inly только с телефона (как WhatsApp); имена контактов — только на телефоне.
// Связи: HTTP — BackendSessionClient.callsRequest; кадры — MessagesService.sendChannelFrame; экран — Настройки →
// «Связанные устройства»; пара на Kotlin — services/devices/LinkedDevices.kt.
//

import Foundation

/// Устройство учётной записи.
struct LinkedDevice: Identifiable, Equatable {
    /// Id устройства.
    let id: String
    /// Телефон учётной записи.
    let primary: Bool
    /// ios | android | desktop.
    let platform: String?
    /// Имя в списке.
    let name: String?
    /// Открытый ключ (для меток).
    let publicKey: String?
    /// Когда привязано.
    let linkedAt: Date?
    /// Последняя активность.
    let lastSeenAt: Date?
    /// Это устройство.
    let current: Bool

    init?(json: [String: Any]) {
        guard let id = (json["device_id"] as? String)?.lowercased() else { return nil }
        self.id = id
        primary = (json["role"] as? String) == "primary"
        platform = json["platform"] as? String
        name = json["name"] as? String
        publicKey = json["public_key"] as? String
        linkedAt = (json["linked_at"] as? NSNumber).map { Date(timeIntervalSince1970: $0.doubleValue) }
        lastSeenAt = (json["last_seen_at"] as? NSNumber).map { Date(timeIntervalSince1970: $0.doubleValue) }
        current = json["current"] as? Bool ?? false
    }
}

/// Отказ операций с устройствами.
enum LinkedDevicesFailure: Error, Equatable {
    /// Код устарел или не найден — обновить QR на компьютере.
    case codeInvalid
    /// Уже 4 привязанных.
    case tooMany
    /// Нет сети или сервер не ответил.
    case network
    /// Другое (статус, код).
    case server(code: String?, status: Int)
}

/// Связанные устройства.
@MainActor
@Observable
final class LinkedDevicesService {
    /// Сколько устройств можно привязать.
    static let maxLinked = 4
    /// Префикс QR привязки.
    static let qrPrefix = "inly-link:"

    /// Последний загруженный список (телефон первым).
    private(set) var devices: [LinkedDevice] = []

    @ObservationIgnored private let client: () -> BackendSessionClient?
    @ObservationIgnored private let sendFrame: ([String: Any]) -> Void
    /// Где лежит ключ меток (C-0042).
    @ObservationIgnored private let secure: SecureStoring

    init(client: @escaping () -> BackendSessionClient?, sendFrame: @escaping ([String: Any]) -> Void,
         secure: SecureStoring = KeychainStore()) {
        self.client = client
        self.sendFrame = sendFrame
        self.secure = secure
    }

    /// Привязанные (без телефона).
    var linked: [LinkedDevice] { devices.filter { !$0.primary } }

    /// Загрузить список.
    @discardableResult
    func refresh() async -> Bool {
        guard let object = try? await request("GET", "v1/devices") else { return false }
        devices = (object["devices"] as? [Any] ?? []).compactMap { ($0 as? [String: Any]).flatMap(LinkedDevice.init(json:)) }
        return true
    }

    /// Привязать по содержимому QR [scanned]; удача — список обновлён.
    func link(scanned: String, name: String? = nil) async throws {
        var body: [String: Any] = ["code": scanned.trimmingCharacters(in: .whitespacesAndNewlines)]
        if let name { body["name"] = name }
        _ = try await request("POST", "v1/devices/link", body: body)
        await refresh()
    }

    /// Отвязать устройство.
    func unlink(id: String) async throws {
        _ = try await request("DELETE", "v1/devices/\(id)")
        devices.removeAll { $0.id == id }
    }

    /// Метки (id контакта → имя) и ключ меток (C-0042) каждому привязанному устройству из последнего списка; шлёт только телефон.
    func publishLabels(_ names: [String: String]) {
        guard devices.first(where: \.current)?.primary == true,
              let plain = try? JSONSerialization.data(withJSONObject: names) else { return }
        let labelsKey = self.labelsKey()
        for device in linked {
            guard let key = device.publicKey, let box = LabelsCipher.seal(recipientSPKI: key, plain: plain) else { continue }
            var frame: [String: Any] = ["type": "labels_sync", "to_device_id": device.id, "box": box]
            if let keyBox = LabelsCipher.seal(recipientSPKI: key, plain: Data(labelsKey.utf8)) { frame["key_box"] = keyBox }
            sendFrame(frame)
        }
    }

    /// Метка с десктопа (`labels_set`) → id контакта и метка (nil — снять); не открылась — nil.
    func openLabel(iv: String, ct: String) -> (contactID: String, label: String?)? {
        guard let plain = LabelsCipher.open(key: labelsKey(), iv: iv, ct: ct),
              let object = (try? JSONSerialization.jsonObject(with: plain)) as? [String: Any],
              let id = (object["contact_id"] as? String)?.lowercased() else { return nil }
        let label = (object["label"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        return (id, label?.isEmpty == false ? label : nil)
    }

    /// Ключ меток учётной записи в Keychain; создаётся при первом обращении.
    private func labelsKey() -> String {
        if let key = secure.string(for: Self.labelsKeyAccount) { return key }
        let key = LabelsCipher.newKey()
        secure.set(key, for: Self.labelsKeyAccount)
        return key
    }

    /// Запись ключа меток в Keychain.
    private static let labelsKeyAccount = "inly.labels_key"

    /// Запрос с токеном; отказ сервера — LinkedDevicesFailure.
    private func request(_ method: String, _ path: String, body: [String: Any]? = nil) async throws -> [String: Any] {
        guard let backend = client() else { throw LinkedDevicesFailure.network }
        let reply: BackendSessionClient.CallsReply
        do {
            reply = try await backend.callsRequest(method, path, body: body)
        } catch {
            throw LinkedDevicesFailure.network
        }
        guard (200..<300).contains(reply.status) else {
            let code = reply.object["code"] as? String
            switch code {
            case "link_code_invalid": throw LinkedDevicesFailure.codeInvalid
            case "too_many_devices": throw LinkedDevicesFailure.tooMany
            default: throw LinkedDevicesFailure.server(code: code, status: reply.status)
            }
        }
        return reply.object
    }
}
