//
//  AttachmentSource.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: выбранное для отправки до подготовки: данные фото из галереи, снимок камеры, файл видео или уже
//  готовое вложение (документ).
//  Зачем: Ф9b — «HD» выбирается в листе отправки, поэтому фото и видео сжимаются только при «Отправить».
//  Связи: PendingAttachment, ContactChatViewModel+Attachments, AttachmentPreparer.
//

import UIKit

/// Источник вложения.
enum AttachmentSource {
    /// Фото из галереи (HEIC, JPEG, PNG).
    case photoData(Data)
    /// Снимок камеры.
    case photo(UIImage)
    /// Видео (временный файл).
    case video(URL)
    /// Готовое вложение (документ).
    case prepared(ChatAttachment)
}
