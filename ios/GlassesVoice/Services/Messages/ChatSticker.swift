//
//  ChatSticker.swift
//  Inly · Services · Messages
//
//  Что делает: стикер сообщения (C-0072, ADR-079) — ссылка `{p, i, e}` на картинку набора: id набора, id стикера,
//  эмодзи. Тот же JSON — в шифрованном содержимом (`st`), в истории на устройстве и в пакете истории.
//  Зачем: стикер не вложение — файл по сети с каждым сообщением не ходит; картинку даёт StickerStore.
//  Связи: ChatMessage.sticker, E2eContent.sticker; протокол — e2e.md § «Стикеры».
//

import Foundation

/// Стикер.
struct ChatSticker: Codable, Equatable, Hashable {
    /// id набора (`[a-z0-9-]{1,32}`).
    var pack: String
    /// id стикера в наборе.
    var id: String
    /// Эмодзи стикера — запасной текст и подпись в списке чатов.
    var emoji: String

    /// Имена полей протокола.
    enum CodingKeys: String, CodingKey {
        /// Набор — `p`.
        case pack = "p"
        /// Стикер — `i`.
        case id = "i"
        /// Эмодзи — `e`.
        case emoji = "e"
    }

    /// Базовый набор, вшитый в приложение.
    static let basePack = "inly"
    /// «Мои стикеры» этого устройства (C-0126, ADR-115): в сообщении уходят картинкой, а не ссылкой.
    static let ownPack = "my"
    /// Эмодзи — до 16 UTF-16 (составные с ZWJ).
    static let maxEmoji = 16

    /// Годный id набора или стикера.
    static func validID(_ value: String) -> Bool {
        (1...32).contains(value.count) && value.unicodeScalars.allSatisfy {
            ("a"..."z").contains($0) || ("0"..."9").contains($0) || $0 == "-"
        }
    }

    /// Годный стикер: id по формату протокола, эмодзи не пустое и короткое.
    var isValid: Bool {
        Self.validID(pack) && Self.validID(id) && Self.validEmoji(emoji)
    }

    /// Стикер из «Моих».
    var isOwn: Bool { pack == Self.ownPack }

    /// Годное эмодзи стикера.
    static func validEmoji(_ value: String) -> Bool {
        !value.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && value.utf16.count <= maxEmoji
    }

    /// Тот же стикер с id в нижнем регистре; кривой — nil.
    var normalized: ChatSticker? {
        let sticker = ChatSticker(pack: pack.lowercased(), id: id.lowercased(), emoji: emoji)
        return sticker.isValid ? sticker : nil
    }
}
