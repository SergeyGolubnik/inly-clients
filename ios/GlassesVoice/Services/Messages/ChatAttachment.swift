//
//  ChatAttachment.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: вложение сообщения на телефоне — вид (фото, видео, документ, голосовое), тип, имя, размер, длительность,
//  размеры кадра, файл в папке вложений, id на сервере и состояние передачи (загрузка, скачивание, прогресс).
//  Зачем: Ф9b (plans/2026-10-16-attachments.md; вопрос 20 — «да» 12.10): пузырь рисуется до загрузки файла (размеры с
//  сервера), файл — только на этом iPhone, на сервере — до подтверждения получателем.
//  Связи: ChatMessage (поле `attachment`), MessageFeedAttachment (лента), AttachmentFiles (файлы),
//  MessagesService+Attachments (передача), InlyAttachmentBubble (вид).
//

import Foundation

/// Вложение сообщения.
struct ChatAttachment: Equatable, Codable {
    /// Вид вложения (значения — протокол сервера).
    enum Kind: String, Codable, CaseIterable {
        /// Фото, видео, документ, голосовое.
        case image, video, file, voice
    }

    /// Передача файла сейчас.
    enum Transfer: String, Codable {
        /// Ничего не передаётся.
        case idle
        /// Своё — грузится на сервер.
        case uploading
        /// Чужое — скачивается.
        case downloading
    }

    /// Вид.
    let kind: Kind
    /// MIME-тип.
    var mime: String
    /// Имя документа; nil — у фото, видео и голосовых.
    var name: String?
    /// Размер файла, байт.
    var size: Int
    /// Длительность голосового и видео, мс.
    var durationMs: Int?
    /// Ширина кадра фото и видео.
    var width: Int?
    /// Высота кадра.
    var height: Int?
    /// Имя файла в папке вложений; nil — файла на телефоне нет.
    var localFile: String?
    /// Голосовое: файл переведённой речи (WAV) в папке вложений; nil — не переводили (ADR-0044).
    var translatedFile: String?
    /// Id на сервере; nil — своё ещё не загружено.
    var serverID: String?
    /// Файл ещё лежит на сервере (чужое можно скачать).
    var available = false
    /// Передача.
    var transfer: Transfer = .idle
    /// Доля передачи 0…1 (пока `transfer` не `idle`).
    var progress = 0.0
    /// Видеокружок (`vn`, C-0054, ADR-074): квадратное видео показывается кругом; nil — нет (старые записи истории без поля).
    var videoNote: Bool?

    /// Свой стикер (`sk`, C-0126, ADR-115): эмодзи; картинка показывается без пузыря. nil — обычное вложение.
    var stickerEmoji: String?

    /// Типы картинки своего стикера: с прозрачностью (e2e.md § «Свой стикер»).
    static let stickerTypes: Set<String> = ["image/webp", "image/png"]
    /// Самый большой файл стикера, байт.
    static let maxStickerBytes = 1024 * 1024

    /// Картинка, которая может быть своим стикером.
    var canBeSticker: Bool { kind == .image && Self.stickerTypes.contains(mime.lowercased()) && size <= Self.maxStickerBytes }

    /// Кружок ли это: признак и квадратное видео.
    var isVideoNote: Bool { videoNote == true && isSquareVideo }

    /// Квадратное видео: только такое показывается кружком (e2e.md § «Видеокружок»).
    var isSquareVideo: Bool { kind == .video && (width ?? 0) > 0 && width == height }

    /// Файл есть на телефоне.
    var isLocal: Bool { localFile != nil }

    /// Чужое уже не скачать: на телефоне нет, на сервере удалено (срок или «удалить у всех»).
    var isGone: Bool { !isLocal && !available && transfer == .idle }
}
