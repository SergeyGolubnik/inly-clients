//
//  ContactChatViewModel+Stickers.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: стикеры в чате (C-0072, ADR-079) — открыть лист выбора из композера и отправить стикер: лист
//  закрывается, стикер уходит сообщением (ответом, если отвечаем), недавние пополняются.
//  Зачем: стикер — ссылка в содержимом сообщения, поэтому отправка идёт тем же путём, что текст, и отличается только
//  телом; решения «что можно» (правка, нет наборов) — здесь, а не во вью (ADR-0009).
//  Связи: ContactChatViewModel, MessagesService (sendSticker), StickerStore, ChatSticker, ChatStickerSheet;
//  аналог на Android — ChatStickers.kt.
//

import Foundation

/// Стикеры в чате.
extension ContactChatViewModel {
    /// Кнопка стикеров в композере: есть наборы, можно писать и не идёт правка сообщения (ADR-079 п.4).
    var canStickers: Bool { stickers != nil && editingID == nil && canWrite }

    /// Кнопка-смайлик нажата: лист выбора; нет наборов — листа нет.
    func openStickers() {
        guard canStickers else { return }
        stickerSheetShown = true
    }

    /// Касание стикера в листе: лист закрывается, стикер уходит в чат ответом на выбранное сообщение (как текст),
    /// отказ — уведомлением экрана. Недавние пополняются сразу: отправка могла не дойти, но выбор был.
    func sendSticker(_ sticker: ChatSticker) async {
        guard canStickers, let messages else { return }
        stickerSheetShown = false
        notice = nil
        stickers?.used(sticker)
        // Ответ на (как в обычной отправке); полоска ответа сбрасывается перед отправкой.
        let replyTo = replyingToID.flatMap(message)?.id
        replyingToID = nil
        if let failure = await messages.sendSticker(sticker, to: contactID, replyTo: replyTo) {
            notice = failure.sendText
        }
    }
}
