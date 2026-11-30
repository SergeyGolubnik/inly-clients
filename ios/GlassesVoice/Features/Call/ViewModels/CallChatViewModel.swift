//
//  CallChatViewModel.swift
//  Inly · Звонок · Модель
//
//  Что делает: лист чата с гостем во время звонка — реплики, поле ввода, «Отправить»; пока лист открыт, реплики гостя
//  прочитаны; чат недоступен (собеседник — не браузер) — подпись вместо поля.
//  Зачем: 2.0-B, Ф9 (вопрос 11a): окно чата на странице `/c/<код>` и ответ из приложения звонящего.
//  Связи: CallEngine (`guestChat`, `sendGuestMessage`), CallChatRow, CallChatSheet; CallGuestChatTests.
//

import Foundation
import Observation

/// Модель листа чата с гостем.
@MainActor
@Observable
final class CallChatViewModel {
    /// Текст поля.
    var text = ""

    /// Звонки.
    private let calls: CallEngine

    /// Модель над движком звонка.
    init(calls: CallEngine) {
        self.calls = calls
    }

    /// Реплики для показа.
    var rows: [CallChatRow] { calls.guestChat.lines.map(CallChatRow.init(line:)) }

    /// Можно писать.
    var isAvailable: Bool { calls.canChatWithGuest }

    /// Подпись вместо поля (чат недоступен или звонок кончился); nil — поле есть.
    var unavailableText: String? {
        if isAvailable { return nil }
        return calls.guestChat.isUnavailable ? L10n.Call.chatUnavailable : L10n.Call.chatEnded
    }

    /// Пусто — подсказка.
    var emptyText: String { L10n.Call.chatEmpty }

    /// Можно отправить.
    var canSend: Bool { isAvailable && !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    /// Лист открыт / закрыт.
    func setOpen(_ open: Bool) {
        calls.guestChat.isOpen = open
    }

    /// «Отправить».
    func send() {
        guard canSend else { return }
        calls.sendGuestMessage(text)
        text = ""
    }
}
