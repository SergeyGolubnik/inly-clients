//
//  ContactChatViewModel+Voice.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: голосовые в чате: микрофон композера (удержать — запись, влево — отмена, вверх — замок, отпустить —
//  отправить), короткое касание — кнопка меняет режим «голос ↔ кружок» (C-0054); слушать / пауза и скорость в пузыре;
//  не во время разговора, перевода и звонка.
//  Зачем: Ф9b — голосовые «как в WhatsApp» (перевод голосового — отдельной фазой после «да» на цену).
//  Связи: ContactChatViewModel(+VideoNote), VoiceRecorder, VoicePlayer, AttachmentPreparer, InlyVoiceControl.
//

import AVFoundation
import Foundation

/// Голосовые.
extension ContactChatViewModel {
    /// Кратчайшее голосовое, мс (короче — случайное касание; было 1000 — держать приходилось долго, владелец 16.10).
    static var minVoiceMs: Int { 500 }

    /// Кнопка записи в композере: микрофон голосового или камера кружка (C-0054); nil — вложения выключены.
    var voiceControl: InlyVoiceControl? {
        guard canAttach else { return nil }
        // Кнопка пишет кружок: на ней камера, запись ведёт `videoRecorder` (C-0054).
        let video = videoNoteMode
        return InlyVoiceControl(isRecording: video ? videoRecorder.isRecording : recorder.isRecording,
                                isLocked: video ? videoNoteLocked : voiceLocked,
                                elapsed: ChatAttachment.duration(Int((video ? videoRecorder.elapsed : recorder.elapsed) * 1000)),
                                videoMode: video,
                                modeLabel: video ? L10n.Chat.videoNoteSwitchToVoice : L10n.Chat.videoNoteSwitchToVideo,
                                recordLabel: video ? L10n.Chat.videoNoteRecord : L10n.Chat.voiceRecord,
                                cancelHint: L10n.Chat.voiceSlideCancel, lockLabel: L10n.Chat.voiceLock, deleteLabel: L10n.Common.actionDelete,
                                sendLabel: L10n.Chat.composerSend,
                                onStart: { [weak self] in
                                    if video { self?.startVideoNote() } else { self?.startVoice() }
                                }, onCancel: { [weak self] in
                                    if video { self?.cancelVideoNote() } else { self?.cancelVoice() }
                                },
                                onLock: { [weak self] in
                                    if video { self?.lockVideoNote() } else { self?.voiceLocked = true }
                                }, onFinish: { [weak self] in
                                    if video { self?.finishVideoNote() } else { self?.finishVoice() }
                                })
    }

    /// Палец на микрофоне: запись (первый раз — только вопрос о микрофоне).
    func startVoice() {
        guard !recorder.isRecording else { return }
        voiceLocked = false
        if media?.audioBusy() == true {
            notice = L10n.Chat.voiceBusy
            return
        }
        media?.player.stop()
        switch AVAudioApplication.shared.recordPermission {
        case .granted:
            recorder.start { [weak self] in self?.notice = L10n.Chat.voiceMicDenied }
        case .undetermined:
            Task { _ = await recorder.requestPermission() }
        default:
            notice = L10n.Chat.voiceMicDenied
        }
    }

    /// Отмена записи.
    func cancelVoice() {
        recorder.cancel()
        voiceLocked = false
    }

    /// Отпустили (или «Отправить» с замком): короче `minVoiceMs` — кнопка меняет режим «голос ↔ кружок» (C-0054),
    /// иначе — отправка.
    func finishVoice() {
        voiceLocked = false
        // Отпустили раньше, чем запись пошла, или запись короче порога: это короткое касание, а не голосовое.
        guard let result = recorder.stop() else {
            switchRecordingMode()
            return
        }
        guard result.durationMs >= Self.minVoiceMs else {
            try? FileManager.default.removeItem(at: result.url)
            switchRecordingMode()
            return
        }
        guard let preparer, let messages else { return }
        do {
            let attachment = try preparer.voice(result.url, durationMs: result.durationMs)
            // Ответ — к голосовому.
            let replyTo = replyingToID
            replyingToID = nil
            Task { [contactID] in
                if let failure = await messages.send(attachment: attachment, caption: "", to: contactID, replyTo: replyTo) { notice = failure.sendText }
            }
        } catch {
            notice = attachmentErrorText(error)
        }
    }

    /// Слушать / пауза; файла ещё нет — скачать.
    func playVoice(_ row: ChatMessageRow) {
        guard let file = row.attachmentFile, let files = messages?.store.files else {
            Task { await openAttachment(row) }
            return
        }
        if media?.audioBusy() == true {
            notice = L10n.Chat.voiceBusy
            return
        }
        if media?.player.toggle(id: row.id, url: files.url(for: file)) == false { notice = L10n.Chat.attachFailurePrepare }
    }

    /// Строка ленты с миниатюрой и состоянием проигрывания голосового.
    func decorated(_ row: ChatMessageRow) -> ChatMessageRow {
        var copy = withThumbnail(row)
        if let player = media?.player { copy.applyVoicePlayback(player) }
        return copy
    }
}
