//
//  ShoppingItem.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: строит следующее изменение позиции списка.
//  Зачем: исправленное дома количество и отметка из магазина должны сохраниться одновременно.
//  Связи: ChatMessage.shop, E2eContent, history-package.md, ADR-098.
//

import Foundation

/// Строка списка с максимальной известной версией.
struct ShoppingItem: Identifiable, Equatable {
    /// Идентификатор позиции.
    let id: String
    /// Название с количеством.
    let name: String
    /// Уже купили.
    let bought: Bool
    /// Последняя версия.
    let rev: Int

    /// Изменить название или количество, сохранив отметку.
    func rename(_ name: String) -> ShoppingChange {
        ShoppingChange(id: id, op: UUID().uuidString.lowercased(), rev: rev + 1,
                       name: name.trimmingCharacters(in: .whitespacesAndNewlines))
    }

    /// Отметить покупку либо вернуть её в список.
    func check(_ bought: Bool) -> ShoppingChange {
        ShoppingChange(id: id, op: UUID().uuidString.lowercased(), rev: rev + 1, bought: bought)
    }

    /// Последующие правки уже не вернут эту позицию.
    func remove() -> ShoppingChange {
        ShoppingChange(id: id, op: UUID().uuidString.lowercased(), rev: rev + 1, removed: true)
    }
}
