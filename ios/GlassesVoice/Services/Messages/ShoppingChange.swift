//
//  ShoppingChange.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: задаёт допустимые изменения и проверяет формат покупки.
//  Зачем: исправленное дома количество и отметка из магазина должны сохраниться одновременно.
//  Связи: ChatMessage.shop, E2eContent, history-package.md, ADR-098.
//

import Foundation

/// Операция над одним полем позиции. При повторной отправке сохраняются оба UUID и версия.
struct ShoppingChange: Codable, Equatable {
    /// Ограничение общего формата Android и iOS в единицах UTF-16.
    static let maxName = 120
    /// Идентификатор позиции.
    let id: String
    /// Идентификатор операции.
    let op: String
    /// Логическая версия позиции без привязки к часам устройства.
    let rev: Int
    /// Создание либо переименование.
    var name: String?
    /// Конкретная отметка вместо команды переключения.
    var bought: Bool?
    /// Удаление всегда окончательно для этого id.
    var removed: Bool?

    /// Только корректные операции из группы участвуют в расчёте списка.
    var normalized: ShoppingChange? {
        guard UUID(uuidString: id)?.uuidString.lowercased() == id,
              UUID(uuidString: op)?.uuidString.lowercased() == op,
              (1...1_000_000_000).contains(rev),
              [name != nil, bought != nil, removed != nil].filter({ $0 }).count == 1,
              rev != 1 || name != nil, removed != false else { return nil }
        var result = self
        if let name {
            let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !trimmed.isEmpty, trimmed.utf16.count <= Self.maxName else { return nil }
            result.name = trimmed
        }
        return result
    }

    /// Отдельный id даже у одноимённых покупок.
    static func add(_ name: String) -> ShoppingChange {
        ShoppingChange(id: UUID().uuidString.lowercased(), op: UUID().uuidString.lowercased(), rev: 1,
                       name: name.trimmingCharacters(in: .whitespacesAndNewlines))
    }
}
