//
//  CommunicationChatActions.swift
//  Inly · Общение · Отображение
//
//  Что делает: четыре намерения строки чата (закрепить, без звука, архив, удалить) одним значением для подвью; по ним
//  же — кнопки свайпа и пункты меню долгого нажатия с подписями по состоянию строки.
//  Зачем: 2.0-B, Ф9c — одна строка чата в списке и в «Архиве» без дублирования действий (ADR-0009: подвью без логики).
//  Связи: CommunicationViewModel+Chats (собирает), CommunicationChatRow (показывает), InlySwipeAction, ContactRowModel.
//

import Foundation

/// Намерения строки чата.
struct CommunicationChatActions {
    /// Закрепить / открепить.
    let pin: (ContactRowModel) -> Void
    /// Без звука / со звуком.
    let mute: (ContactRowModel) -> Void
    /// В архив / из архива.
    let archive: (ContactRowModel) -> Void
    /// Удалить чат (после вопроса).
    let delete: (ContactRowModel) -> Void

    /// Действия свайпа вправо: закрепить (в архиве закреплять нельзя — пусто).
    func leading(for row: ContactRowModel) -> [InlySwipeAction] {
        guard !row.archived else { return [] }
        return [InlySwipeAction(title: row.pinned ? L10n.Chat.listUnpin : L10n.Chat.listPin,
                                symbol: row.pinned ? InlySymbol.unpin : InlySymbol.pin, role: .accent) { pin(row) }]
    }

    /// Действия свайпа влево: без звука, архив, удалить (у группы «Удалить чат» нет — только «Выйти» в «Инфо», C-0051).
    func trailing(for row: ContactRowModel) -> [InlySwipeAction] {
        var items = [InlySwipeAction(title: row.muted ? L10n.Chat.listUnmute : L10n.Chat.listMute,
                                     symbol: row.muted ? InlySymbol.unmute : InlySymbol.mute) { mute(row) },
                     InlySwipeAction(title: row.archived ? L10n.Chat.listUnarchive : L10n.Chat.listArchive,
                                     symbol: row.archived ? InlySymbol.unarchive : InlySymbol.archive) { archive(row) }]
        if !row.isGroup {
            items.append(InlySwipeAction(title: L10n.Chat.listDelete, symbol: InlySymbol.delete, role: .destructive) { delete(row) })
        }
        return items
    }
}
