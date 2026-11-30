//
//  VoiceRecorder.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: запись голосового в файл AAC m4a (моно, 32 кбит/с): разрешение микрофона, начать, остановить (файл и
//  длительность), отменить; сколько записано — для композера; предел — 15 минут.
//  Зачем: Ф9b — голосовые «как в WhatsApp»; свой AVAudioRecorder, не звук звонка (WebRTCCallAudio);
//  вход — только встроенный микрофон (ERR-0236), длительность — по файлу; звуковая сессия и рекордер готовятся вне главного
//  потока — запись видна с касания (ERR-0237).
//  Связи: ContactChatViewModel+Voice, AttachmentPreparer (вложение из записи).
//

import AVFoundation
import Observation

/// Запись голосового.
@MainActor
@Observable
final class VoiceRecorder {
    /// Идёт запись (с касания микрофона, пока сессия ещё готовится, — тоже).
    private(set) var isRecording = false
    /// Записано, секунды.
    private(set) var elapsed: TimeInterval = 0
    /// Рекордер.
    @ObservationIgnored private var recorder: AVAudioRecorder?
    /// Обновление времени.
    @ObservationIgnored private var timer: Timer?
    /// Подготовка сессии и рекордера после касания (отменяется, если отпустили раньше).
    @ObservationIgnored private var preparing: Task<Void, Never>?
    /// Предел записи, секунды.
    nonisolated static let maxSeconds: TimeInterval = 15 * 60

    /// Микрофон разрешён (спрашивает при первом разе).
    func requestPermission() async -> Bool {
        await AVAudioApplication.requestRecordPermission()
    }

    /// Начать запись во временный файл: «запись» — сразу с касания, звуковая сессия и рекордер — в фоне (на iPhone до
    /// ~0,5 с; в главном потоке касание «висело» и короткое удержание не засчитывалось — ERR-0237, владелец 16.10).
    /// `onFailure` — микрофон недоступен.
    func start(onFailure: @escaping @MainActor () -> Void) {
        guard !isRecording else { return }
        isRecording = true
        elapsed = 0
        // Касание микрофона — для журнала: через сколько пошла запись.
        let pressed = Date()
        preparing = Task { [weak self] in
            // Рекордер, уже пишущий в файл; nil — микрофон недоступен.
            let made = await Self.makeRecorder()
            guard let self else { return }
            guard !Task.isCancelled, isRecording else {
                // Отпустили раньше, чем запись пошла: файл и сессия не нужны (сессию не трогаем, если уже идёт новая запись).
                made?.stop()
                made?.deleteRecording()
                if !isRecording { Self.deactivateSession() }
                return
            }
            preparing = nil
            guard let made else {
                isRecording = false
                onFailure()
                return
            }
            recorder = made
            AppLog.shared.note(.audio, "голосовое: запись пошла через \(Int(Date().timeIntervalSince(pressed) * 1000)) мс")
            timer = Timer.scheduledTimer(withTimeInterval: 0.2, repeats: true) { [weak self] _ in
                Task { @MainActor in self?.elapsed = self?.recorder?.currentTime ?? 0 }
            }
        }
    }

    /// Звуковая сессия и рекордер вне главного потока; nil — микрофон недоступен.
    nonisolated private static func makeRecorder() async -> AVAudioRecorder? {
        // Временный файл записи.
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("voice-\(UUID().uuidString).m4a")
        let settings: [String: Any] = [AVFormatIDKey: kAudioFormatMPEG4AAC, AVSampleRateKey: 24_000, AVNumberOfChannelsKey: 1,
                                       AVEncoderBitRateKey: 32_000]
        do {
            // Только встроенный микрофон: с Bluetooth HFP iOS берёт вход у часов (HUAWEI), маршрут переключается
            // посреди записи и рекордер останавливается (ERR-0236; часы — не гарнитура, как в AudioRouting).
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker])
            try session.setActive(true)
            if let builtIn = session.availableInputs?.first(where: { $0.portType == .builtInMic }) { try? session.setPreferredInput(builtIn) }
            let recorder = try AVAudioRecorder(url: url, settings: settings)
            guard recorder.record(forDuration: maxSeconds) else {
                AppLog.trace(.audio, "голосовое: запись не началась")
                return nil
            }
            return recorder
        } catch {
            AppLog.trace(.audio, "голосовое: микрофон недоступен — \(error.localizedDescription)")
            return nil
        }
    }

    /// Остановить: файл и длительность (мс); nil — записи не было (в том числе отпустили, пока она готовилась).
    func stop() -> (url: URL, durationMs: Int)? {
        guard let recorder, isRecording else {
            finish()
            return nil
        }
        recorder.stop()
        finish()
        // Длительность — по самому файлу: прерванная запись короче времени удержания.
        let duration = (try? AVAudioPlayer(contentsOf: recorder.url).duration) ?? 0
        AppLog.shared.note(.audio, "голосовое: записано \(Int(duration * 1000)) мс")
        return (recorder.url, Int(duration * 1000))
    }

    /// Отменить: файл удаляется.
    func cancel() {
        recorder?.stop()
        recorder?.deleteRecording()
        finish()
    }

    /// Сброс состояния и звуковой сессии.
    private func finish() {
        preparing?.cancel()
        preparing = nil
        timer?.invalidate()
        timer = nil
        recorder = nil
        isRecording = false
        Self.deactivateSession()
    }

    /// Звуковая сессия больше не нужна: другим приложениям — снова звук.
    nonisolated private static func deactivateSession() {
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }
}
