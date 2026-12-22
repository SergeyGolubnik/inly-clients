//
//  ShoppingList.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: сводит изменения покупок одной группы независимо от порядка их доставки.
//  Зачем: исправленное дома количество и отметка из магазина должны сохраниться одновременно.
//  Связи: ChatMessage.shop, E2eContent, history-package.md, ADR-098.
//

import Foundation

/// Список и состояние его очереди. Удаления в очереди учитываются даже при пустом списке.
struct ShoppingList: Equatable {
    /// Позиции, сначала нужные.
    let items: [ShoppingItem]
    /// Есть неотправленные изменения.
    let pending: Bool
    /// Идентификаторы для ручного повтора.
    let failedIDs: [String]

    /// Покупки из локальной истории одной группы, порядок как в Kotlin.
    static func from(_ messages: [ChatMessage]) -> ShoppingList {
        let rows = messages.filter { !$0.deleted && $0.shop != nil }
        let changes = Dictionary(grouping: rows.compactMap(\.shop), by: \.id)
        let items = changes.values.compactMap(resolve).sorted { lhs, rhs in
            if lhs.bought != rhs.bought { return !lhs.bought }
            if lhs.name.utf16.elementsEqual(rhs.name.utf16) { return lhs.id < rhs.id }
            return lhs.name.utf16.lexicographicallyPrecedes(rhs.name.utf16)
        }
        let pending = rows.filter { $0.outgoing && $0.delivery != .sent }
        return ShoppingList(items: items, pending: !pending.isEmpty, failedIDs: pending.filter { $0.delivery == .failed }.map(\.id))
    }

    /// По каждому полю сравниваем пару (версия, UUID). Без создания покупка не появляется.
    private static func resolve(_ changes: [ShoppingChange]) -> ShoppingItem? {
        func earlier(_ lhs: ShoppingChange, _ rhs: ShoppingChange) -> Bool { (lhs.rev, lhs.op) < (rhs.rev, rhs.op) }
        guard let first = changes.first(where: { $0.rev == 1 }), !changes.contains(where: { $0.removed == true }),
              let name = changes.filter({ $0.name != nil }).max(by: earlier)?.name else { return nil }
        let bought = changes.filter { $0.bought != nil }.max(by: earlier)?.bought ?? false
        return ShoppingItem(id: first.id, name: name, bought: bought, rev: changes.map(\.rev).max() ?? 1)
    }
}
