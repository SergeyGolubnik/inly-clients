//
//  AttachmentPrepareError.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: отказ подготовки вложения: файл не прочитать или он больше предела сервера (байт).
//  Зачем: Ф9b — экран показывает понятную подпись до попытки отправки (25 МБ — с сервера).
//  Связи: AttachmentPreparer, ContactChatViewModel+Attachments.
//

import Foundation

/// Отказ подготовки вложения.
enum AttachmentPrepareError: Error, Equatable {
    /// Файл не прочитать (повреждён, неизвестный формат, не экспортируется).
    case unreadable
    /// Больше предела, байт.
    case tooLarge(Int)
}
