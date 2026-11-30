//
//  PendingAttachment.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: лист «Отправить» до отправки: выбранные источники, превью первого, название и подпись, можно ли
//  выбрать «HD» (фото и видео).
//  Зачем: Ф9b — подпись и качество, как в WhatsApp, перед отправкой.
//  Связи: AttachmentSendSheet, ContactChatViewModel+Attachments, AttachmentSource.
//

import UIKit

/// Вложение перед отправкой.
struct PendingAttachment: Identifiable {
    /// Id листа.
    let id = UUID()
    /// Источники по порядку выбора.
    let sources: [AttachmentSource]
    /// Превью первого (фото или кадр видео); nil — значок документа.
    let preview: UIImage?
    /// Название: вид или имя документа.
    let title: String
    /// Подпись: размер, длительность, «+2».
    let detail: String?
    /// Можно выбрать «HD».
    let allowsHD: Bool
}
