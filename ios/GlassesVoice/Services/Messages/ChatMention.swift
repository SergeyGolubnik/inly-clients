//
//  ChatMention.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: упоминание участника группы в тексте — member_id и отрезок «@Имя» (смещение и длина в единицах
//  UTF-16, как у NSString и Kotlin String).
//  Зачем: разметка уходит внутри шифрованного содержимого (`m`, protocol/groups.md § «Упоминания», ADR-072): получатель
//  подсвечивает отрезок и понимает, что упомянули его; имена у каждого свои — по тексту их не распознать.
//  Связи: ChatMessage.mentions, E2eContent.mentions, HistoryUploader/HistoryReader; аналог Android — ChatMention.kt.
//

import Foundation

/// Упоминание участника группы.
struct ChatMention: Codable, Equatable, Hashable {
    /// `member_id` упомянутого.
    var memberID: String
    /// Начало «@Имя» в тексте (UTF-16).
    var offset: Int
    /// Длина отрезка (UTF-16).
    var length: Int

    /// Имена полей протокола (`id`, `o`, `l`).
    enum CodingKeys: String, CodingKey {
        /// `member_id`.
        case memberID = "id"
        /// Смещение.
        case offset = "o"
        /// Длина.
        case length = "l"
    }

    /// Конец отрезка (не включая).
    var end: Int { offset + length }

    /// Предел упоминаний в сообщении (как `mentions` протокола).
    static let max = 50

    /// Объект пакета истории и JSON-содержимого.
    var json: [String: Any] { ["id": memberID, "o": offset, "l": length] }

    /// Из объекта пакета истории; неполный — nil.
    init?(json: [String: Any]) {
        guard let id = json["id"] as? String, let o = json["o"] as? Int, let l = json["l"] as? Int else { return nil }
        self.init(memberID: id.lowercased(), offset: o, length: l)
    }

    /// Упоминание по полям.
    init(memberID: String, offset: Int, length: Int) {
        self.memberID = memberID
        self.offset = offset
        self.length = length
    }

    /// Годные упоминания для `text`: внутри текста, с «@», длина > 1, без пересечений, по порядку, не больше `max`.
    static func valid(_ text: String?, _ mentions: [ChatMention]?) -> [ChatMention] {
        guard let text, !text.isEmpty, let mentions, !mentions.isEmpty else { return [] }
        let units = Array(text.utf16)
        var lastEnd = 0
        var out: [ChatMention] = []
        for m in mentions.sorted(by: { $0.offset < $1.offset }) where out.count < max {
            guard m.offset >= lastEnd, m.length > 1, m.end <= units.count, units[m.offset] == 0x40 else { continue }
            lastEnd = m.end
            out.append(m)
        }
        return out
    }

    /// Сдвиг после обрезки `dropped` единиц UTF-16 в начале текста; ушедшее за начало — пропадает.
    static func shifted(_ mentions: [ChatMention], by dropped: Int) -> [ChatMention] {
        mentions.compactMap { m in
            var moved = m
            moved.offset -= dropped
            return moved.offset >= 0 ? moved : nil
        }
    }

    /// Упоминания старого текста после правки на `new`: «@Имя» ищется в новом тексте по порядку; нет — снято.
    static func carried(old: String?, new: String, _ mentions: [ChatMention]?) -> [ChatMention] {
        let oldText = (old ?? "") as NSString
        let newText = new as NSString
        var from = 0
        return valid(old, mentions).compactMap { m in
            let token = oldText.substring(with: NSRange(location: m.offset, length: m.length))
            let found = newText.range(of: token, range: NSRange(location: from, length: newText.length - from))
            guard found.location != NSNotFound else { return nil }
            from = found.location + found.length
            return ChatMention(memberID: m.memberID, offset: found.location, length: m.length)
        }
    }

    /// Сколько единиц UTF-16 пробелов и переводов строк в начале `text` (их срезает отправка).
    static func leadingTrim(_ text: String) -> Int {
        text.prefix { $0.isWhitespace || $0.isNewline }.utf16.count
    }
}
