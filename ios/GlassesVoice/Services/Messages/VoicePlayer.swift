//
//  VoicePlayer.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: проигрывание голосовых в чате: одно за раз, пауза и продолжение, доля проигранного, скорость
//  1× → 1,5× → 2×; закончилось — сброс.
//  Зачем: Ф9b — голосовые «как в WhatsApp»; не трогает звук разговора и звонка (во время них не играет).
//  Связи: ContactChatViewModel+Voice, InlyAttachmentView (дорожка и скорость).
//

import AVFoundation
import Observation

/// Проигрыватель голосовых.
@MainActor
@Observable
final class VoicePlayer: NSObject, AVAudioPlayerDelegate {
    /// Скорости по кругу.
    static let rates: [Float] = [1, 1.5, 2]

    /// Какое сообщение играет; nil — тишина.
    private(set) var playingID: String?
    /// Сообщение на паузе (продолжится с того же места).
    private(set) var pausedID: String?
    /// Доля проигранного текущего.
    private(set) var progress = 0.0
    /// Скорость.
    private(set) var rate: Float = 1
    /// Плеер.
    @ObservationIgnored private var player: AVAudioPlayer?
    /// Обновление доли.
    @ObservationIgnored private var timer: Timer?

    /// Слушать / пауза сообщения `id` из файла `url`; false — файл не открыть.
    @discardableResult
    func toggle(id: String, url: URL) -> Bool {
        if playingID == id {
            player?.pause()
            pausedID = id
            playingID = nil
            timer?.invalidate()
            return true
        }
        if pausedID == id, let player {
            player.play()
            playingID = id
            pausedID = nil
            startTimer()
            return true
        }
        stop()
        guard let player = try? AVAudioPlayer(contentsOf: url) else { return false }
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .spokenAudio)
        try? AVAudioSession.sharedInstance().setActive(true)
        player.enableRate = true
        player.rate = rate
        player.delegate = self
        player.play()
        self.player = player
        playingID = id
        progress = 0
        startTimer()
        return true
    }

    /// Следующая скорость (и сразу у играющего).
    func cycleRate() {
        // Номер текущей скорости.
        let index = Self.rates.firstIndex(of: rate) ?? 0
        rate = Self.rates[(index + 1) % Self.rates.count]
        player?.rate = rate
    }

    /// Остановить всё.
    func stop() {
        player?.stop()
        player = nil
        timer?.invalidate()
        playingID = nil
        pausedID = nil
        progress = 0
    }

    /// Доля проигранного раз в 0,1 с.
    private func startTimer() {
        timer?.invalidate()
        timer = Timer.scheduledTimer(withTimeInterval: 0.1, repeats: true) { [weak self] _ in
            Task { @MainActor in
                guard let self, let player = self.player, player.duration > 0 else { return }
                self.progress = player.currentTime / player.duration
            }
        }
    }

    /// Закончилось — сброс.
    nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
        Task { @MainActor in self.stop() }
    }
}
