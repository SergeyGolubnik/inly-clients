//
// HistoryReader.swift
// Inly iOS · Services · Устройства
//
// Что делает: читает открытый текст пакета истории (protocol/history-package.md): кадры `u32 BE длина ‖ заголовок JSON ‖ тело`;
// `chat` → сообщения, `file` → файл в папку вложений и привязка к сообщению, `file_ref` (копия в облаке, C-0065) — в `refs`.
// Неизвестные кадры пропускаются, испорченный кадр заканчивает чтение (прочитанное остаётся).
// Зачем: перенос на новый телефон по QR и копия в облаке кладут историю в базу этого iPhone (раньше iOS пакеты только собирал).
// Связи: HistoryUploader (запись того же формата), MessagesStore.importHistory, BackupService, TransferService;
// пара на Kotlin — services/devices/HistoryTransfer.kt (HistoryPackage.read); тест — HistoryReaderTests.
//

import Foundation
import UniformTypeIdentifiers

/// Чтение пакета истории.
enum HistoryReader {
    /// Предел заголовка кадра.
    private static let maxHeader = 64 * 1024 * 1024

    /// Пакет `url` → id контакта → сообщения; файлы кадров `file` — в `files`, ссылки `file_ref` — в `refs`.
    static func read(_ url: URL, files: AttachmentFiles?, refs: inout [FileRef]) -> [String: [ChatMessage]] {
        var labels: [String: String] = [:]
        return read(url, files: files, refs: &refs, labels: &labels)
    }

    /// То же, и имена контактов кадра `labels` (ERR-0091) — в `labels`, id в нижнем регистре.
    static func read(_ url: URL, files: AttachmentFiles?, refs: inout [FileRef], labels: inout [String: String]) -> [String: [ChatMessage]] {
        var profile = ""
        return read(url, files: files, refs: &refs, labels: &labels, profile: &profile)
    }

    /// То же, и своё имя кадра `profile` (ERR-0101) — в `profile`.
    static func read(_ url: URL, files: AttachmentFiles?, refs: inout [FileRef], labels: inout [String: String],
                     profile: inout String) -> [String: [ChatMessage]] {
        var channelKeys: [String: [Int: String]] = [:]
        return read(url, files: files, refs: &refs, labels: &labels, profile: &profile, channelKeys: &channelKeys)
    }

    /// То же, и ключи эпох каналов кадра `channel_keys` (C-0073) — в `channelKeys`, id канала в нижнем регистре.
    static func read(_ url: URL, files: AttachmentFiles?, refs: inout [FileRef], labels: inout [String: String],
                     profile: inout String, channelKeys: inout [String: [Int: String]]) -> [String: [ChatMessage]] {
        var chats: [String: [ChatMessage]] = [:]
        guard let handle = try? FileHandle(forReadingFrom: url) else { return chats }
        defer { try? handle.close() }
        while let lengthBytes = try? handle.read(upToCount: 4), lengthBytes.count == 4 {
            let length = Int(lengthBytes.reduce(UInt32(0)) { $0 << 8 | UInt32($1) })
            guard length > 0, length <= maxHeader, let json = try? handle.read(upToCount: length), json.count == length,
                  let header = (try? JSONSerialization.jsonObject(with: json)) as? [String: Any] else { break }
            let size = (header["size"] as? NSNumber)?.intValue ?? 0
            switch header["type"] as? String {
            case "chat":
                readChat(header, into: &chats)
            case "file":
                guard let body = try? handle.read(upToCount: size), body.count == size else { return chats }
                readFile(header, body: body, chats: &chats, files: files)
            case "file_ref":
                if let ref = fileRef(header) { refs.append(ref) }
            case "labels":
                for (id, name) in header["labels"] as? [String: String] ?? [:] { labels[id.lowercased()] = name }
            case "profile":
                profile = header["name"] as? String ?? ""
            case "channel_keys":
                for (id, list) in header["keys"] as? [String: [[String: Any]]] ?? [:] {
                    var eps: [Int: String] = [:]
                    for k in list { if let ep = (k["ep"] as? NSNumber)?.intValue, let key = k["k"] as? String { eps[ep] = key } }
                    if !eps.isEmpty { channelKeys[id.lowercased()] = eps }
                }
            default:
                if size > 0 { _ = try? handle.seek(toOffset: (try handle.offset()) + UInt64(size)) }
            }
        }
        return chats
    }

    /// Привязать файл `name` к вложению сообщения; true — привязан.
    @discardableResult
    static func attach(_ chats: inout [String: [ChatMessage]], contactID: String, messageID: String, name: String) -> Bool {
        let contact = contactID.lowercased(), message = messageID.lowercased()
        guard let index = chats[contact]?.firstIndex(where: { $0.id == message }), chats[contact]?[index].attachment != nil else { return false }
        chats[contact]?[index].attachment?.localFile = name
        return true
    }

    /// Сервисная строка таймера исчезающих (`service: "dt"`, history-package.md, C-0068).
    static let serviceTimer = "dt"

    /// Сообщение из кадра (HistoryMessage); nil — без id или неизвестное сервисное.
    static func message(_ object: [String: Any], contactID: String) -> ChatMessage? {
        guard let id = (object["id"] as? String)?.lowercased(), !id.isEmpty,
              let created = (object["created_at"] as? NSNumber)?.doubleValue else { return nil }
        // Неизвестное сервисное — мимо (как в ленте, e2e.md); строка таймера без срока — тоже.
        let service = object["service"] as? String
        let timer = service == serviceTimer ? (object["disappear_s"] as? NSNumber).map { max(0, $0.intValue) } : nil
        if service != nil, timer == nil { return nil }
        func date(_ key: String) -> Date? { (object[key] as? NSNumber).map { Date(timeIntervalSince1970: $0.doubleValue) } }
        var message = ChatMessage(id: id, clientID: object["client_id"] as? String, contactID: contactID,
                                  outgoing: object["outgoing"] as? Bool ?? false, text: object["text"] as? String,
                                  createdAt: Date(timeIntervalSince1970: created))
        message.replyTo = (object["reply_to"] as? String)?.lowercased()
        message.forwarded = object["forwarded"] as? Bool ?? false
        message.editedAt = date("edited_at")
        message.deleted = object["deleted"] as? Bool ?? false
        message.deliveredAt = date("delivered_at")
        message.readAt = date("read_at")
        message.reactionMine = object["reaction_mine"] as? String
        message.reactionPeer = object["reaction_peer"] as? String
        message.attachment = (object["attachment"] as? [String: Any]).flatMap(attachment)
        // Исчезающие (C-0068): срок — из `expires_at`; истёкшие убирает MessagesStore.importHistory.
        if let expires = (object["expires_at"] as? NSNumber)?.doubleValue {
            message.expiresAt = Date(timeIntervalSince1970: expires)
            let dt = Int(expires - created)
            message.disappearS = dt > 0 ? dt : nil
        }
        message.disappearSet = timer
        // Группа (C-0051): кто написал и реакции участников.
        message.senderMemberID = (object["sender_member_id"] as? String)?.lowercased()
        message.senderName = object["sender_name"] as? String
        if let reactions = object["member_reactions"] as? [String: String], !reactions.isEmpty {
            message.memberReactions = Dictionary(reactions.map { ($0.key.lowercased(), $0.value) }, uniquingKeysWith: { a, _ in a })
        }
        if let marks = (object["mentions"] as? [[String: Any]])?.compactMap(ChatMention.init(json:)), !marks.isEmpty {
            message.mentions = marks
        }
        if let preview = object["link_preview"] as? [String: Any],
           let data = try? JSONSerialization.data(withJSONObject: preview) {
            message.linkPreview = try? JSONDecoder().decode(LinkPreview.self, from: data)
        }
        // Опрос группы (C-0070): итог на момент сборки — голоса без времени, любой живой голос новее.
        if let poll = object["poll"] as? [String: Any], let q = poll["q"] as? String, let o = poll["o"] as? [String],
           ChatPoll.optionsRange.contains(o.count) {
            let votes = (poll["votes"] as? [String: [Int]]) ?? [:]
            message.poll = ChatPoll(question: q, options: o, multi: poll["multi"] as? Bool ?? false, anon: poll["anon"] as? Bool ?? false,
                                    ballots: Dictionary(votes.map {
                                        ($0.key.lowercased(), PollBallot(choices: $0.value, at: .distantPast, seq: 0))
                                    }, uniquingKeysWith: { a, _ in a }),
                                    closed: poll["closed"] as? Bool ?? false)
        }
        // Для списка из пакета действуют те же ограничения, что и при обычной доставке.
        if let shop = object["shop"], !(shop is NSNull) {
            guard GroupChat.isGroup(contactID), let fields = shop as? [String: Any],
                  let data = try? JSONSerialization.data(withJSONObject: fields),
                  let change = try? JSONDecoder().decode(ShoppingChange.self, from: data),
                  let valid = change.normalized else { return nil }
            message.shop = valid
        }
        if let cal = object["cal"], !(cal is NSNull) {
            guard GroupChat.isGroup(contactID), message.shop == nil, let fields = cal as? [String: Any],
                  let data = try? JSONSerialization.data(withJSONObject: fields),
                  let change = try? JSONDecoder().decode(CalendarChange.self, from: data),
                  let valid = change.normalized else { return nil }
            message.cal = valid
        }
        if let alb = object["alb"], !(alb is NSNull) {
            guard GroupChat.isGroup(contactID), message.shop == nil, message.cal == nil, let fields = alb as? [String: Any],
                  let data = try? JSONSerialization.data(withJSONObject: fields),
                  let change = try? JSONDecoder().decode(AlbumChange.self, from: data),
                  let valid = change.complete(hasFile: message.attachment != nil) else { return nil }
            message.alb = valid
        }
        // Стикер (C-0072) — `{p, i, e}`, как `st` в e2e.md.
        if let sticker = object["sticker"] as? [String: Any], let data = try? JSONSerialization.data(withJSONObject: sticker) {
            message.sticker = (try? JSONDecoder().decode(ChatSticker.self, from: data))?.normalized
        }
        // Отметка (C-0121) и геопозиция (C-0118) — как `ar` и `loc` в e2e.md; трансляция переносится завершённой.
        if let mark = object["ar"] as? [String: Any], let data = try? JSONSerialization.data(withJSONObject: mark) {
            message.arrivalMark = (try? JSONDecoder().decode(ArrivalContent.self, from: data))?.model
        }
        // SOS (C-0117) — как `sos` в e2e.md.
        if let mark = object["sos"] as? [String: Any], let data = try? JSONSerialization.data(withJSONObject: mark) {
            message.sos = (try? JSONDecoder().decode(SosContent.self, from: data))?.model
        }
        if let place = object["loc"] as? [String: Any], let data = try? JSONSerialization.data(withJSONObject: place) {
            let model = (try? JSONDecoder().decode(LocationContent.self, from: data))?.model
            message.location = model?.isLive == true ? model?.finished() : model
        }
        return message
    }

    /// Вложение из кадра; nil — неизвестный вид.
    private static func attachment(_ object: [String: Any]) -> ChatAttachment? {
        guard let kind = (object["kind"] as? String).flatMap(ChatAttachment.Kind.init(rawValue:)),
              let mime = object["mime"] as? String else { return nil }
        var out = ChatAttachment(kind: kind, mime: mime, name: object["name"] as? String,
                              size: (object["size"] as? NSNumber)?.intValue ?? 0,
                              durationMs: (object["duration_ms"] as? NSNumber)?.intValue,
                              width: (object["width"] as? NSNumber)?.intValue, height: (object["height"] as? NSNumber)?.intValue,
                              videoNote: object["video_note"] as? Bool == true ? true : nil)
        if out.canBeSticker, let emoji = object["sticker_emoji"] as? String, ChatSticker.validEmoji(emoji) { out.stickerEmoji = emoji }
        return out
    }

    /// Кадр чата: сообщения к своему контакту.
    private static func readChat(_ header: [String: Any], into chats: inout [String: [ChatMessage]]) {
        guard let contact = (header["contact_id"] as? String)?.lowercased(), let list = header["messages"] as? [[String: Any]] else { return }
        chats[contact, default: []] += list.compactMap { message($0, contactID: contact) }
    }

    /// Кадр файла: байты в папку вложений и привязка к сообщению.
    private static func readFile(_ header: [String: Any], body: Data, chats: inout [String: [ChatMessage]], files: AttachmentFiles?) {
        guard let files, let contact = (header["contact_id"] as? String)?.lowercased(),
              let messageID = (header["message_id"] as? String)?.lowercased(),
              let attachment = chats[contact]?.first(where: { $0.id == messageID })?.attachment,
              let name = try? files.write(body, extension: fileExtension(mime: attachment.mime, name: attachment.name),
                                          fileName: attachment.kind == .file ? attachment.name : nil) else { return }
        attach(&chats, contactID: contact, messageID: messageID, name: name)
    }

    /// Расширение файла: документ — из имени, иначе по MIME-типу (как MessagesService.fileExtension, но без главного потока).
    static func fileExtension(mime: String, name: String?) -> String {
        if let name, !(name as NSString).pathExtension.isEmpty { return (name as NSString).pathExtension }
        return UTType(mimeType: mime)?.preferredFilenameExtension ?? "bin"
    }

    /// Кадр `file_ref`; nil — неполный.
    private static func fileRef(_ header: [String: Any]) -> FileRef? {
        guard let contact = header["contact_id"] as? String, let message = header["message_id"] as? String,
              let object = header["object"] as? String, let key = header["key"] as? String else { return nil }
        return FileRef(contactID: contact, messageID: message, object: object, key: key, size: (header["size"] as? NSNumber)?.intValue ?? 0)
    }
}
