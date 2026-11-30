//
//  ChatMediaContext.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: зависимости экрана чата для вложений и голосовых: миниатюры, проигрыватель, включены ли вложения на
//  сервере, предел файла, занят ли звук (разговор, перевод, звонок).
//  Зачем: Ф9b — модель экрана получает их одним значением из контейнера; тесты и превью обходятся без них.
//  Связи: ContactChatViewModel(+Attachments, +Voice), AppContainer.
//

import Foundation

/// Вложения и голосовые экрана чата.
@MainActor
struct ChatMediaContext {
    /// Миниатюры фото и видео.
    let thumbnails: AttachmentThumbnails
    /// Проигрыватель голосовых.
    let player: VoicePlayer
    /// Вложения включены на сервере.
    let attachmentsAvailable: () -> Bool
    /// Предел файла, байт.
    let maxBytes: () -> Int
    /// Звук занят: идёт разговор с ассистентом, перевод или звонок.
    let audioBusy: () -> Bool
}
