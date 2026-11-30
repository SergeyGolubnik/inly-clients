//
//  AttachmentSlot.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: ответ сервера на запрос загрузки вложения — id и размер одной части.
//  Зачем: Ф9b — файл грузится частями не больше `partBytes` (nginx пускает тело ≤ 1 МБ).
//  Связи: AttachmentUpload, BackendSessionClient+Attachments, MessagesService+Attachments.
//

import Foundation

/// Место для загрузки вложения.
struct AttachmentSlot: Equatable {
    /// Id вложения на сервере.
    let id: String
    /// Размер части, байт.
    let partBytes: Int
}
