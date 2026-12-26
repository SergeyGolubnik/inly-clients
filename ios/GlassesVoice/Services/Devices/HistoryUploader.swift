//
// HistoryUploader.swift
// Inly iOS · Services · Устройства
//
// Что делает: перенос истории телефон → привязанное устройство (C-0042, ADR-056, protocol/history-package.md): собирает пакет
// из своей истории (чаты и файлы вложений, новые первыми до 300 МБ) во временный файл, шифрует случайным ключом AES-256-GCM
// частями по 524 288 байт, ключ — ECIES ключом устройства (LabelsCipher), загружает `POST /v1/devices/history` + части.
// Зачем: «что видишь на телефоне, то видишь на десктопе» без хранения истории на сервере (ADR-014).
// Связи: MessagesStore (история и файлы), BackendSessionClient (запросы); пара на Kotlin — services/devices/HistoryTransfer.kt
// (там же чтение пакета на десктопе); тест — HistoryUploaderTests.
//

import CryptoKit
import Foundation

/// Сборка и загрузка пакета истории.
enum HistoryUploader {
    /// Кусок открытого текста на одну часть.
    static let chunk = 524_288
    /// Предел файлов вложений в пакете.
    static let filesLimit = 300 * 1024 * 1024

    /// Собрать пакет из `chats` и загрузить устройству `deviceID` с открытым ключом `publicKey`; true — загружен целиком.
    static func send(chats: [String: [ChatMessage]], files: AttachmentFiles?, deviceID: String, publicKey: String,
                     client: BackendSessionClient) async -> Bool {
        let plain = FileManager.default.temporaryDirectory.appendingPathComponent("history-\(UUID().uuidString).plain")
        defer { try? FileManager.default.removeItem(at: plain) }
        do {
            try write(chats: chats, files: files, to: plain)
        } catch {
            return false
        }
        return await upload(plain, kind: "history", deviceID: deviceID, publicKey: publicKey, client: client)
    }

    /// Перенос на новый телефон (C-0065): пакет `kind=transfer` своему же `deviceID`, ключ пакета — ECIES на одноразовый
    /// ключ `agreementKey` из QR нового телефона; true — загружен целиком.
    static func sendTransfer(chats: [String: [ChatMessage]], files: AttachmentFiles?, deviceID: String, agreementKey: String,
                             labels: [String: String] = [:], profile: String = "", channelKeys: [String: [Int: String]] = [:],
                             client: BackendSessionClient) async -> Bool {
        let plain = FileManager.default.temporaryDirectory.appendingPathComponent("transfer-\(UUID().uuidString).plain")
        defer { try? FileManager.default.removeItem(at: plain) }
        do {
            try write(chats: chats, files: files, to: plain, labels: labels, profile: profile, channelKeys: channelKeys)
        } catch {
            return false
        }
        return await upload(plain, kind: "transfer", deviceID: deviceID, publicKey: agreementKey, client: client)
    }

    /// Снимок фото из книги `photos` (id контакта → миниатюра) устройству пакетом kind=photos (C-0043, ADR-057).
    static func sendPhotos(_ photos: [String: Data], deviceID: String, publicKey: String, client: BackendSessionClient) async -> Bool {
        let plain = FileManager.default.temporaryDirectory.appendingPathComponent("photos-\(UUID().uuidString).plain")
        defer { try? FileManager.default.removeItem(at: plain) }
        do {
            try PhotosPackage.write(photos, to: plain)
        } catch {
            return false
        }
        return await upload(plain, kind: "photos", deviceID: deviceID, publicKey: publicKey, client: client)
    }

    /// Зашифровать файл `plain` ключом пакета и загрузить частями; true — загружен целиком.
    private static func upload(_ plain: URL, kind: String, deviceID: String, publicKey: String, client: BackendSessionClient) async -> Bool {
        let key = SymmetricKey(size: .bits256)
        guard let box = LabelsCipher.sealKey(recipientSPKI: publicKey, key: key),
              let length = (try? FileManager.default.attributesOfItem(atPath: plain.path)[.size] as? NSNumber)?.intValue,
              let handle = try? FileHandle(forReadingFrom: plain) else { return false }
        defer { try? handle.close() }
        let parts = (length + chunk - 1) / chunk
        let size = length + parts * 28
        guard let created = try? await client.callsRequest("POST", "v1/devices/history",
                                                           body: ["to_device_id": deviceID, "size": size, "box": box, "kind": kind]),
              (200..<300).contains(created.status), let id = created.object["id"] as? String else { return false }
        for index in 0..<parts {
            guard let piece = try? handle.read(upToCount: chunk), let part = seal(piece, key: key) else { return false }
            var sent = false
            for _ in 0..<3 where !sent {
                if let reply = try? await client.bytesRequest("PUT", "v1/devices/history/\(id)/parts/\(index)", body: part),
                   (200..<300).contains(reply.status) { sent = true }
            }
            if !sent { return false }
        }
        return true
    }

    /// Часть: iv(12) ‖ шифротекст ‖ тег(16).
    static func seal(_ plain: Data, key: SymmetricKey) -> Data? {
        guard let box = try? AES.GCM.seal(plain, using: key) else { return nil }
        return Data(box.nonce) + box.ciphertext + box.tag
    }

    /// Открытый текст пакета — кадры `u32 big-endian длина ‖ заголовок JSON ‖ тело`.
    /// Копия в облаке (C-0065): `files` = nil, вложения — ссылками `refs` (кадры `file_ref`); имена контактов — `labels`;
    /// своё имя — `profile` (кадр `profile`, ERR-0101), пусто — кадра нет.
    static func write(chats: [String: [ChatMessage]], files: AttachmentFiles?, to url: URL, now: Date = Date(),
                      refs: [FileRef] = [], labels: [String: String] = [:], profile: String = "",
                      channelKeys: [String: [Int: String]] = [:]) throws {
        FileManager.default.createFile(atPath: url.path, contents: nil)
        let out = try FileHandle(forWritingTo: url)
        defer { try? out.close() }
        func frame(_ header: [String: Any], _ body: Data = Data()) throws {
            let json = try JSONSerialization.data(withJSONObject: header)
            var length = UInt32(json.count).bigEndian
            try out.write(contentsOf: Data(bytes: &length, count: 4))
            try out.write(contentsOf: json)
            if !body.isEmpty { try out.write(contentsOf: body) }
        }
        try frame(["type": "history", "version": 1, "created_at": Int(now.timeIntervalSince1970)])
        if !labels.isEmpty { try frame(["type": "labels", "labels": labels]) }
        if !profile.isEmpty { try frame(["type": "profile", "name": profile]) }
        // Ключи эпох каналов (C-0073, history-package.md): без них новое устройство ждёт ключ от авторов.
        if !channelKeys.isEmpty {
            let keys = channelKeys.mapValues { eps in eps.sorted { $0.key < $1.key }.map { ["ep": $0.key, "k": $0.value] } }
            try frame(["type": "channel_keys", "keys": keys])
        }
        for (contactID, list) in chats {
            let sent = list.filter { packable($0, now: now) }
            guard !sent.isEmpty else { continue }
            var header: [String: Any] = ["type": "chat", "contact_id": contactID, "messages": sent.map(json)]
            // Таймер личного чата — последняя строка `svc: "dt"` (C-0068); у группы — открытое поле группы.
            if let timer = sent.last(where: \.isService)?.disappearSet, timer > 0 { header["disappear_s"] = timer }
            try frame(header)
        }
        for ref in refs { try frame(ref.frame) }
        guard let files else { return }
        var total = 0
        let withFiles = chats.values.joined().filter { packable($0, now: now) && $0.attachment?.localFile != nil }
            .sorted { $0.createdAt > $1.createdAt }
        for message in withFiles {
            guard let name = message.attachment?.localFile, let data = try? Data(contentsOf: files.url(for: name)),
                  total + data.count <= filesLimit else { continue }
            total += data.count
            try frame(["type": "file", "contact_id": message.contactID, "message_id": message.id, "size": data.count], data)
        }
    }

    /// Сообщение идёт в пакет: принято сервером и не истекло к `now` (C-0068, history-package.md); строки таймера
    /// группы — локальные (таймер группы открыт на сервере), в пакет не идут.
    static func packable(_ message: ChatMessage, now: Date) -> Bool {
        message.delivery == .sent && !message.isExpired(now) && !(message.isService && GroupChat.isGroup(message.contactID))
    }

    /// Сообщение в пакете (HistoryMessage).
    static func json(_ message: ChatMessage) -> [String: Any] {
        func seconds(_ date: Date?) -> Any { date.map { Int($0.timeIntervalSince1970) } ?? NSNull() }
        var object: [String: Any] = [
            "id": message.id, "client_id": message.clientID ?? NSNull(), "outgoing": message.outgoing, "text": message.text ?? NSNull(),
            "reply_to": message.replyTo ?? NSNull(), "forwarded": message.forwarded, "created_at": Int(message.createdAt.timeIntervalSince1970),
            "edited_at": seconds(message.editedAt), "deleted": message.deleted, "delivered_at": seconds(message.deliveredAt),
            "read_at": seconds(message.readAt), "reaction_mine": message.reactionMine ?? NSNull(), "reaction_peer": message.reactionPeer ?? NSNull(),
            "attachment": NSNull(),
        ]
        // Исчезающие (C-0068): срок — `expires_at` (`dt` в пакете не пишется); строка таймера — `service` + `disappear_s`.
        if let expiresAt = message.expiresAt { object["expires_at"] = Int(expiresAt.timeIntervalSince1970) }
        if let timer = message.disappearSet {
            object["service"] = HistoryReader.serviceTimer
            object["disappear_s"] = timer
        }
        // Группа (C-0051): кто написал и реакции участников.
        if let sender = message.senderMemberID { object["sender_member_id"] = sender }
        if let name = message.senderName { object["sender_name"] = name }
        if let reactions = message.memberReactions, !reactions.isEmpty { object["member_reactions"] = reactions }
        // Упоминания (C-0052) — как `m` в groups.md.
        if let mentions = message.mentions, !mentions.isEmpty { object["mentions"] = mentions.map(\.json) }
        // Превью ссылки (C-0053) — как `lp` в e2e.md.
        if let preview = message.linkPreview, let data = try? JSONEncoder().encode(preview),
           let json = try? JSONSerialization.jsonObject(with: data) {
            object["link_preview"] = json
        }
        // Опрос (C-0070) — итог: голоса номерами по `member_id`, отозванные не пишутся.
        if let poll = message.poll {
            object["poll"] = ["q": poll.question, "o": poll.options, "multi": poll.multi, "anon": poll.anon,
                              "votes": poll.ballots.filter { !$0.value.choices.isEmpty }.mapValues(\.choices),
                              "closed": poll.closed] as [String: Any]
        }
        if let shop = message.shop, let data = try? JSONEncoder().encode(shop) {
            object["shop"] = try? JSONSerialization.jsonObject(with: data)
        }
        if let cal = message.cal, let data = try? JSONEncoder().encode(cal) {
            object["cal"] = try? JSONSerialization.jsonObject(with: data)
        }
        if let alb = message.alb, let data = try? JSONEncoder().encode(alb) {
            object["alb"] = try? JSONSerialization.jsonObject(with: data)
        }
        // Стикер (C-0072) — `{p, i, e}`.
        if let sticker = message.sticker {
            object["sticker"] = ["p": sticker.pack, "i": sticker.id, "e": sticker.emoji]
        }
        // Отметка (C-0121) и геопозиция (C-0118) — как в e2e.md; у трансляции координаты не переносятся.
        if let mark = message.arrivalMark, let data = try? JSONEncoder().encode(ArrivalContent(mark)) {
            object["ar"] = try? JSONSerialization.jsonObject(with: data)
        }
        // SOS (C-0117) — как в e2e.md.
        if let mark = message.sos, let data = try? JSONEncoder().encode(SosContent(mark)) {
            object["sos"] = try? JSONSerialization.jsonObject(with: data)
        }
        if let place = message.location, let data = try? JSONEncoder().encode(LocationContent.packed(place)) {
            object["loc"] = try? JSONSerialization.jsonObject(with: data)
        }
        if let a = message.attachment {
            var file: [String: Any] = ["kind": a.kind.rawValue, "mime": a.mime, "size": a.size, "name": a.name ?? NSNull(),
                                       "duration_ms": a.durationMs ?? NSNull(), "width": a.width ?? NSNull(), "height": a.height ?? NSNull()]
            // Кружок (C-0054) — `video_note`, у остальных поля нет.
            if a.videoNote == true { file["video_note"] = true }
            // Свой стикер (C-0126) — эмодзи.
            if let emoji = a.stickerEmoji { file["sticker_emoji"] = emoji }
            object["attachment"] = file
        }
        return object
    }
}
