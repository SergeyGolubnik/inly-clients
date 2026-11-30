//
//  AttachmentViewerTarget.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: что открыть на весь экран: файл вложения, его вид и (для фото) картинка.
//  Зачем: Ф9b — просмотр фото и видео, документы — QuickLook.
//  Связи: AttachmentViewerScreen, ContactChatViewModel+Attachments, ContactMediaViewModel.
//

import UIKit

/// Вложение для просмотра.
struct AttachmentViewerTarget: Identifiable {
    /// Id сообщения.
    let id: String
    /// Файл.
    let url: URL
    /// Вид.
    let kind: ChatAttachment.Kind
    /// Фото (для фото); nil — видео или документ.
    let image: UIImage?
}
