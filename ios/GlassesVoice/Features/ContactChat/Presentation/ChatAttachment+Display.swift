//
//  ChatAttachment+Display.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: вложение для экрана: название вида («Фото», «Голосовое сообщение»), подпись (размер, длительность),
//  состояние для кита (готово, скачать, передаётся, недоступно) и модель пузыря InlyAttachmentModel.
//  Зачем: Ф9b — пузырь, превью чата и цитата показывают вложение одинаково; тексты — L10n (ADR-0009).
//  Связи: ChatAttachment, InlyAttachmentModel, ChatMessageRow, ContactRowModel.
//

import Foundation

/// Отображение вложения.
extension ChatAttachment {
    /// Название вида для превью и цитаты; кружок — «Видеосообщение» (C-0054).
    var kindTitle: String {
        if isVideoNote { return L10n.Chat.videoNoteLabel }
        // Свой стикер (C-0126): «Стикер 😎».
        if let stickerEmoji { return L10n.Chat.previewSticker(stickerEmoji) }
        switch kind {
        case .image: return L10n.Chat.attachKindPhoto
        case .video: return L10n.Chat.attachKindVideo
        case .file: return L10n.Chat.attachDocument
        case .voice: return L10n.Chat.attachKindVoice
        }
    }

    /// Подпись: видео и голосовое — длительность, фото и документ — размер.
    var detailText: String {
        if kind == .video || kind == .voice, let durationMs { return Self.duration(durationMs) }
        return ByteCountFormatter.string(fromByteCount: Int64(size), countStyle: .file)
    }

    /// Состояние для пузыря.
    var displayState: InlyAttachmentModel.State {
        switch transfer {
        case .uploading: return .transferring(progress)
        case .downloading: return .transferring(nil)
        case .idle:
            if isLocal { return .ready }
            return available ? .download : .gone
        }
    }

    /// Модель пузыря (миниатюру и проигрывание добавляет модель экрана).
    var model: InlyAttachmentModel {
        // Вид кита.
        let modelKind: InlyAttachmentModel.Kind
        switch kind {
        case .image: modelKind = .photo
        case .video: modelKind = .video
        case .file: modelKind = .file
        case .voice: modelKind = .voice
        }
        let aspect = width.flatMap { width in height.map { CGFloat(width) / CGFloat(max(1, $0)) } }
        let state = displayState
        return InlyAttachmentModel(kind: modelKind, aspect: aspect, title: kind == .file ? name : kindTitle, detail: detailText,
                                   state: state, actionLabel: Self.actionLabel(state: state, kind: kind))
    }

    /// Подпись VoiceOver главного действия.
    static func actionLabel(state: InlyAttachmentModel.State, kind: Kind) -> String {
        switch state {
        case .ready: return kind == .voice ? L10n.Chat.voicePlay : L10n.Chat.attachOpen
        case .download: return L10n.Chat.attachDownload
        case .transferring: return ""
        case .gone: return L10n.Chat.attachGone
        }
    }

    /// Длительность «0:07», «12:40».
    static func duration(_ milliseconds: Int) -> String {
        // Секунды целиком.
        let seconds = max(0, milliseconds) / 1000
        return String(format: "%d:%02d", seconds / 60, seconds % 60)
    }
}
