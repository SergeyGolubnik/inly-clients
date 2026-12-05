//
//  CommunicationViewModel+Chats.swift
//  Inly · Общение · Модель экрана
//
//  Что делает: действия со строкой чата — закрепить / открепить (не больше `ContactsStore.maxPinned`), без звука
//  (сервер не шлёт пуш), в архив / из архива, удалить чат (контакт и переписка с этого iPhone, после вопроса).
//  Зачем: 2.0-B, Ф9c — строка чата «как в WhatsApp» (владелец 12.10); вью только пересылает намерения (ADR-0009).
//  Связи: CommunicationViewModel, ContactsStore (закрепы, архив), CommunicationService (без звука, удаление),
//  CommunicationChatActions, CommunicationScreen; CommunicationViewModelTests.
//

import Foundation

/// Действия со строкой чата (Ф9c).
extension CommunicationViewModel {
    /// Действия строки чата для вью.
    var chatActions: CommunicationChatActions {
        CommunicationChatActions(
            pin: { [weak self] row in self?.togglePin(row) },
            mute: { [weak self] row in Task { await self?.toggleMute(row) } },
            archive: { [weak self] row in self?.toggleArchive(row) },
            delete: { [weak self] row in self?.askDelete(row) })
    }

    /// Закрепить или открепить; предел набран — уведомление над списком.
    func togglePin(_ row: ContactRowModel) {
        guard service.store.setPinned(!row.pinned, for: row.id) else {
            chatNotice = L10n.Chat.listPinLimit(ContactsStore.maxPinned)
            return
        }
        AppLog.shared.note(.talk, row.pinned ? "общение: чат откреплён" : "общение: чат закреплён")
    }

    /// Без звука или снова со звуком (на сервере); сбой — уведомление. Группа — `setMuted` своего маршрута (C-0051).
    func toggleMute(_ row: ContactRowModel) async {
        do {
            if row.isGroup, let groupID = GroupChat.groupID(row.id) {
                try await groups?.setMuted(groupID, !row.muted)
            } else {
                try await service.setMuted(!row.muted, for: row.id)
            }
        } catch {
            chatNotice = L10n.Chat.listFailed
        }
    }

    /// В архив или из архива (только на этом iPhone).
    func toggleArchive(_ row: ContactRowModel) {
        service.store.setArchived(!row.archived, for: row.id)
        AppLog.shared.note(.talk, row.archived ? "общение: чат возвращён из архива" : "общение: чат в архиве")
    }

    /// Спросить «Удалить чат с …?».
    func askDelete(_ row: ContactRowModel) {
        deleteCandidate = row
    }

    /// Удалить чат после «Удалить чат»: контакт у себя и переписку на этом iPhone; сбой — уведомление. Строка — из
    /// вопроса (к моменту кнопки `deleteCandidate` уже обнулён закрытием).
    func confirmDelete(_ row: ContactRowModel) async {
        deleteCandidate = nil
        do {
            try await service.delete(contactID: row.id)
        } catch {
            chatNotice = L10n.Chat.listFailed
        }
    }
}
