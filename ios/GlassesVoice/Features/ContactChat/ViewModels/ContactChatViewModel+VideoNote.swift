//
//  ContactChatViewModel+VideoNote.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: видеокружки в чате (C-0054, ADR-074): кнопка записи в режиме кружка (удержать — запись с фронтальной
//  камеры, влево — отмена, вверх — замок, отпустить — отправка), короткое касание — кнопка меняет режим «голос ↔
//  кружок», на пределе 60 с кружок уходит сам; разрешения камеры и микрофона, отправка вложением без подписи.
//  Зачем: кружки «как в Telegram» по образцу голосовых (+Voice); запись ведёт `VideoNoteRecorder`, модель экрана
//  решает, когда её начинать, отменять и отправлять.
//  Связи: ContactChatViewModel, VideoNoteRecorder, AttachmentPreparer, MessagesService, InlyVideoNoteRecorderView;
//  аналог на Android — ChatVideoNote.
//

import AVFoundation
import Foundation

/// Видеокружки.
extension ContactChatViewModel {
    /// Палец лёг на кнопку в режиме кружка: круг предпросмотра и запись с фронтальной камеры (C-0054).
    func startVideoNote() {
        guard !videoRecorder.isRecording else { return }
        videoNoteLocked = false
        if media?.audioBusy() == true {
            notice = L10n.Chat.voiceBusy
            return
        }
        media?.player.stop()
        switch (AVCaptureDevice.authorizationStatus(for: .video), AVAudioApplication.shared.recordPermission) {
        case (.authorized, .granted):
            videoRecorder.start { [weak self] in self?.notice = L10n.Chat.videoNoteCameraDenied }
        case (.notDetermined, _), (_, .undetermined):
            // Первый раз: спрашиваем оба разрешения; выдадут — подсказка нажать снова.
            Task { [weak self] in
                if await VideoNoteRecorder.requestPermissions() {
                    self?.notice = L10n.Chat.videoNoteRecord
                } else {
                    self?.notice = L10n.Chat.videoNoteCameraDenied
                }
            }
        default:
            notice = L10n.Chat.videoNoteCameraDenied
        }
    }

    /// Отмена: влево или корзина.
    func cancelVideoNote() {
        videoRecorder.cancel()
        videoNoteLocked = false
    }

    /// «Замок»: запись продолжается без пальца.
    func lockVideoNote() {
        videoNoteLocked = true
    }

    /// Смена камеры посреди записи (фронт ↔ тыл).
    func flipVideoNoteCamera() {
        videoRecorder.switchCamera()
    }

    /// Палец отпущен, «Отправить» с замком или предел записи: запись останавливается и уходит кружком без подписи;
    /// короче секунды — это короткое касание, кнопка меняет режим.
    func finishVideoNote() {
        // Записи нет или она уже останавливается (предел и отпускание подряд) — повторный вызов ничего не делает.
        guard videoRecorder.isRecording, !videoNoteFinishing else { return }
        videoNoteLocked = false
        videoNoteFinishing = true
        Task { [weak self] in
            guard let self else { return }
            defer { videoNoteFinishing = false }
            guard let record = await videoRecorder.stop() else {
                switchRecordingMode()
                return
            }
            guard let preparer, let messages else { return }
            do {
                let attachment = try await preparer.videoNote(record.url, durationMs: record.durationMs)
                // Ответ — к кружку.
                let replyTo = replyingToID
                replyingToID = nil
                if let failure = await messages.send(attachment: attachment, caption: "", to: contactID, replyTo: replyTo) {
                    notice = failure.sendText
                }
            } catch {
                notice = attachmentErrorText(error)
            }
        }
    }

    /// Короткое касание: кнопка меняет режим — голосовое или кружок (последний выбор запоминается на телефоне).
    func switchRecordingMode() {
        let video = !videoNoteMode
        videoNoteMode = video
        VideoNoteSettings.videoMode = video
        notice = video ? L10n.Chat.videoNoteRecord : L10n.Chat.voiceRecord
    }

    /// Файл кружка на телефоне для проигрывания в ленте; nil — файла нет.
    func videoNoteURL(_ row: ChatMessageRow) -> URL? {
        guard row.isVideoNote, let name = row.attachmentFile else { return nil }
        return messages?.store.files?.url(for: name)
    }
}
