//
//  ChatMessageRow+Voice.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: состояние голосового в строке ленты по проигрывателю: играет / на паузе, доля проигранного, скорость,
//  подпись кнопки.
//  Зачем: одинаково в чате контакта (Ф9b) и в чате Inly (Ф9d Ф3) — правило в одном месте.
//  Связи: ChatMessageRow, VoicePlayer, ContactChatViewModel+Voice.
//
import Foundation

/// Голосовое в строке ленты.
extension ChatMessageRow {
    /// Подгоняет голосовое (готовый файл) под проигрыватель `player`.
    @MainActor
    mutating func applyVoicePlayback(_ player: VoicePlayer) {
        guard attachmentKind == .voice, attachment?.state == .ready else { return }
        // Играет или на паузе — это сообщение.
        let current = player.playingID == id || player.pausedID == id
        let playing = player.playingID == id
        attachment?.isPlaying = playing
        attachment?.playback = current ? player.progress : 0
        attachment?.speedTitle = L10n.Chat.voiceSpeed(player.rate.formatted(.number.precision(.fractionLength(0...1))))
        attachment?.actionLabel = playing ? L10n.Chat.voicePause : L10n.Chat.voicePlay
    }
}
