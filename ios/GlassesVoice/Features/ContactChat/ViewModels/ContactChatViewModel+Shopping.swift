//
//  ContactChatViewModel+Shopping.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: открывает доступ к покупкам текущей группы и повторяет её неотправленные изменения.
//  Зачем: при выходе из группы нельзя продолжать правки, даже если лист уже открыт.
//  Связи: ChatShoppingSheet, MessagesService, ShoppingList (C-0112).
//

import Foundation

/// Покупки доступны всем участникам обычной группы.
extension ContactChatViewModel {
    /// В личном чате, канале и после выхода из группы списка нет.
    var canShop: Bool { canWrite && groupEntry?.group.isChannel == false }

    /// Обновляется из той же локальной истории, что и чат.
    var shoppingList: ShoppingList {
        ShoppingList.from(messages?.store.messages(for: contactID) ?? [])
    }

    /// Отдельный черновик списка остаётся в листе, черновик сообщения не меняется.
    func changeShopping(_ change: ShoppingChange) async {
        guard canShop, let messages else { return }
        _ = await messages.changeShopping(change, to: contactID)
    }

    /// Ручной повтор при ошибке, не дожидаясь переподключения канала.
    func retryShopping() async {
        guard let messages else { return }
        for id in shoppingList.failedIDs {
            guard canShop else { break }
            if case .network = await messages.retry(messageID: id, contactID: contactID) { break }
        }
    }
}
