//
//  VideoNoteRecorder.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: запись видеокружка (C-0054, ADR-074): камера (фронт, смена на тыл посреди записи) и микрофон → MP4,
//  кадр сразу режется в квадрат 400×400 по центру (H.264 ~1 Мбит/с, AAC моно 64 кбит/с); разрешения, начать,
//  остановить (файл и длительность), отменить; сколько записано — для композера; предел — 60 с (`limitReached`).
//  Зачем: кружки «как в Telegram» по образцу голосовых (VoiceRecorder); квадрат при записи — без второго прохода
//  перекодирования (у Android — Media3 после записи, итог тот же). `session` — для слоя предпросмотра на экране.
//  Связи: ContactChatViewModel (экран, H-0087), AttachmentPreparer.videoNote (вложение из записи), VideoNoteCapture (поток
//  кадров); аналог на Android — AndroidVideoNoteRecorder.
//

@preconcurrency import AVFoundation
import CoreImage
import Observation

/// Режим кнопки записи (C-0054): последний выбор «голос / кружок», только на этом телефоне.
enum VideoNoteSettings {
    /// Ключ в UserDefaults (как `messages.videoNoteMode` на Android).
    static let key = "messages.videoNoteMode"

    /// Кнопка пишет кружок; нет записи — голосовое.
    static var videoMode: Bool {
        get { UserDefaults.standard.bool(forKey: key) }
        set { UserDefaults.standard.set(newValue, forKey: key) }
    }
}

/// Запись видеокружка.
@MainActor
@Observable
final class VideoNoteRecorder {
    /// Идёт запись (с касания, пока камера ещё включается, — тоже).
    private(set) var isRecording = false
    /// Записано, секунды.
    private(set) var elapsed: TimeInterval = 0
    /// Снимает фронтальная камера.
    private(set) var frontCamera = true
    /// Записано 60 с — экран останавливает и отправляет.
    var limitReached: Bool { elapsed >= Self.maxSeconds }
    /// Сессия камеры — для `AVCaptureVideoPreviewLayer` круга предпросмотра.
    @ObservationIgnored let session = AVCaptureSession()
    /// Поток кадров и запись в файл.
    @ObservationIgnored private let capture = VideoNoteCapture()
    /// Обновление времени.
    @ObservationIgnored private var timer: Timer?
    /// Включение камеры после касания (отменяется, если отпустили раньше).
    @ObservationIgnored private var preparing: Task<Void, Never>?
    /// Предел записи, секунды.
    nonisolated static let maxSeconds: TimeInterval = 60
    /// Короче — кружок не уходит, секунды.
    nonisolated static let minSeconds: TimeInterval = 1
    /// Сторона квадрата, px.
    nonisolated static let side = 400

    /// Камера и микрофон разрешены (спрашивает при первом разе).
    static func requestPermissions() async -> Bool {
        let camera = await AVCaptureDevice.requestAccess(for: .video)
        let microphone = await AVAudioApplication.requestRecordPermission()
        return camera && microphone
    }

    /// Начать запись во временный файл: «запись» — сразу с касания, камера включается в фоне. `onFailure` — камера или
    /// микрофон недоступны.
    func start(onFailure: @escaping @MainActor () -> Void) {
        guard !isRecording else { return }
        isRecording = true
        elapsed = 0
        frontCamera = true
        let session = session
        let capture = capture
        preparing = Task { [weak self] in
            let started = await capture.start(session: session)
            guard let self else { return }
            guard !Task.isCancelled, isRecording else {
                // Отпустили раньше, чем камера включилась: запись не нужна.
                _ = await capture.finish(keep: false)
                return
            }
            preparing = nil
            guard started else {
                isRecording = false
                onFailure()
                return
            }
            startTimer()
        }
    }

    /// Сменить камеру (фронт ↔ тыл); запись идёт дальше.
    func switchCamera() {
        guard isRecording else { return }
        frontCamera.toggle()
        let front = frontCamera
        let capture = capture
        let session = session
        Task { await capture.useCamera(front: front, session: session) }
    }

    /// Остановить: файл и длительность (мс); nil — записи не было, сорвалась или короче секунды.
    func stop() async -> (url: URL, durationMs: Int)? {
        guard isRecording else { return nil }
        let pending = preparing
        preparing?.cancel()
        preparing = nil
        finishState()
        // Камера ещё включалась — файла нет.
        if pending != nil { return nil }
        guard let result = await capture.finish(keep: true) else { return nil }
        guard Double(result.durationMs) >= Self.minSeconds * 1000 else {
            try? FileManager.default.removeItem(at: result.url)
            return nil
        }
        return (result.url, min(result.durationMs, Int(Self.maxSeconds * 1000)))
    }

    /// Отменить: запись удаляется.
    func cancel() {
        guard isRecording else { return }
        preparing?.cancel()
        preparing = nil
        finishState()
        let capture = capture
        Task { _ = await capture.finish(keep: false) }
    }

    /// Сбрасывает состояние записи.
    private func finishState() {
        timer?.invalidate()
        timer = nil
        isRecording = false
    }

    /// Таймер записанного времени.
    private func startTimer() {
        let started = Date()
        timer = Timer.scheduledTimer(withTimeInterval: 0.1, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.elapsed = Date().timeIntervalSince(started) }
        }
    }
}

/// Поток кадров камеры и микрофона в AVAssetWriter: кадр режется в квадрат при записи. Всё — на своей очереди.
final class VideoNoteCapture: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate, AVCaptureAudioDataOutputSampleBufferDelegate,
    @unchecked Sendable {
    /// Очередь сессии, кадров и записи.
    private let queue = DispatchQueue(label: "chat.inly.videonote")
    /// Выход кадров.
    private let videoOutput = AVCaptureVideoDataOutput()
    /// Выход звука.
    private let audioOutput = AVCaptureAudioDataOutput()
    /// Рендер квадрата.
    private let context = CIContext()
    /// Запись (на очереди).
    private var writer: AVAssetWriter?
    private var videoInput: AVAssetWriterInput?
    private var audioInput: AVAssetWriterInput?
    private var adaptor: AVAssetWriterInputPixelBufferAdaptor?
    /// Время первого и последнего кадра.
    private var firstTime: CMTime?
    private var lastTime: CMTime?
    /// Файл записи.
    private var url: URL?
    /// Сессия этой записи.
    private var session: AVCaptureSession?
    /// Входы камеры и микрофона.
    private var cameraInput: AVCaptureDeviceInput?
    private var micInput: AVCaptureDeviceInput?
    /// Зеркалить кадр (фронтальная камера).
    private var mirrored = true

    /// Настраивает сессию и запускает её; `false` — нет камеры, микрофона или разрешения.
    func start(session: AVCaptureSession) async -> Bool {
        await withCheckedContinuation { continuation in
            queue.async { continuation.resume(returning: self.configure(session)) }
        }
    }

    /// Меняет камеру, не останавливая запись.
    func useCamera(front: Bool, session: AVCaptureSession) async {
        await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
            queue.async {
                session.beginConfiguration()
                if let old = self.cameraInput { session.removeInput(old) }
                if let input = Self.cameraInput(front: front), session.canAddInput(input) {
                    session.addInput(input)
                    self.cameraInput = input
                    self.mirrored = front
                } else if let old = self.cameraInput, session.canAddInput(old) {
                    session.addInput(old)
                }
                self.orient()
                session.commitConfiguration()
                continuation.resume()
            }
        }
    }

    /// Заканчивает запись: `keep` — файл и длительность (мс), иначе файл удаляется; камера выключается.
    func finish(keep: Bool) async -> (url: URL, durationMs: Int)? {
        await withCheckedContinuation { continuation in
            queue.async {
                self.session?.stopRunning()
                self.detach()
                guard let writer = self.writer, let url = self.url, writer.status == .writing else {
                    self.reset(deleting: true)
                    continuation.resume(returning: nil)
                    return
                }
                let duration = self.lastTime.flatMap { last in self.firstTime.map { CMTimeSubtract(last, $0).seconds } } ?? 0
                self.videoInput?.markAsFinished()
                self.audioInput?.markAsFinished()
                writer.finishWriting {
                    self.queue.async {
                        let ok = keep && writer.status == .completed
                        self.reset(deleting: !ok)
                        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
                        continuation.resume(returning: ok ? (url, Int(duration * 1000)) : nil)
                    }
                }
            }
        }
    }

    // MARK: - Сессия (на очереди)

    /// Входы, выходы и звуковая сессия.
    private func configure(_ session: AVCaptureSession) -> Bool {
        guard AVCaptureDevice.authorizationStatus(for: .video) == .authorized,
              AVAudioApplication.shared.recordPermission == .granted,
              let camera = Self.cameraInput(front: true),
              let mic = AVCaptureDevice.default(for: .audio).flatMap({ try? AVCaptureDeviceInput(device: $0) }) else { return false }
        do {
            let audio = AVAudioSession.sharedInstance()
            try audio.setCategory(.playAndRecord, mode: .videoRecording, options: [.defaultToSpeaker])
            try audio.setActive(true)
        } catch {
            AppLog.trace(.audio, "кружок: звук недоступен — \(error.localizedDescription)")
            return false
        }
        session.beginConfiguration()
        session.automaticallyConfiguresApplicationAudioSession = false
        session.sessionPreset = .vga640x480
        session.inputs.forEach(session.removeInput)
        session.outputs.forEach(session.removeOutput)
        guard session.canAddInput(camera), session.canAddInput(mic), session.canAddOutput(videoOutput), session.canAddOutput(audioOutput) else {
            session.commitConfiguration()
            return false
        }
        session.addInput(camera)
        session.addInput(mic)
        videoOutput.videoSettings = [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA]
        videoOutput.alwaysDiscardsLateVideoFrames = true
        videoOutput.setSampleBufferDelegate(self, queue: queue)
        audioOutput.setSampleBufferDelegate(self, queue: queue)
        session.addOutput(videoOutput)
        session.addOutput(audioOutput)
        cameraInput = camera
        micInput = mic
        mirrored = true
        orient()
        session.commitConfiguration()
        guard makeWriter() else { return false }
        self.session = session
        session.startRunning()
        return session.isRunning
    }

    /// Портрет и зеркало фронтальной камеры у выхода кадров.
    private func orient() {
        guard let connection = videoOutput.connection(with: .video) else { return }
        if connection.isVideoRotationAngleSupported(90) { connection.videoRotationAngle = 90 }
        if connection.isVideoMirroringSupported {
            connection.automaticallyAdjustsVideoMirroring = false
            connection.isVideoMirrored = mirrored
        }
    }

    /// Создаёт запись в новый файл: квадрат H.264 и AAC моно.
    private func makeWriter() -> Bool {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("video-note-\(UUID().uuidString).mp4")
        guard let writer = try? AVAssetWriter(outputURL: file, fileType: .mp4) else { return false }
        let side = VideoNoteRecorder.side
        let video = AVAssetWriterInput(mediaType: .video, outputSettings: [
            AVVideoCodecKey: AVVideoCodecType.h264, AVVideoWidthKey: side, AVVideoHeightKey: side,
            AVVideoCompressionPropertiesKey: [AVVideoAverageBitRateKey: 1_000_000, AVVideoProfileLevelKey: AVVideoProfileLevelH264MainAutoLevel],
        ])
        video.expectsMediaDataInRealTime = true
        let audio = AVAssetWriterInput(mediaType: .audio, outputSettings: [
            AVFormatIDKey: kAudioFormatMPEG4AAC, AVNumberOfChannelsKey: 1, AVSampleRateKey: 44_100, AVEncoderBitRateKey: 64_000,
        ])
        audio.expectsMediaDataInRealTime = true
        guard writer.canAdd(video), writer.canAdd(audio) else { return false }
        writer.add(video)
        writer.add(audio)
        adaptor = AVAssetWriterInputPixelBufferAdaptor(assetWriterInput: video, sourcePixelBufferAttributes: [
            kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA,
            kCVPixelBufferWidthKey as String: side, kCVPixelBufferHeightKey as String: side,
        ])
        guard writer.startWriting() else { return false }
        self.writer = writer
        videoInput = video
        audioInput = audio
        url = file
        firstTime = nil
        lastTime = nil
        return true
    }

    /// Отвязывает выходы от делегата и убирает входы.
    private func detach() {
        videoOutput.setSampleBufferDelegate(nil, queue: nil)
        audioOutput.setSampleBufferDelegate(nil, queue: nil)
        guard let session else { return }
        session.beginConfiguration()
        session.inputs.forEach(session.removeInput)
        session.outputs.forEach(session.removeOutput)
        session.commitConfiguration()
    }

    /// Сбрасывает запись; `deleting` — файл удаляется.
    private func reset(deleting: Bool) {
        if deleting, let url { try? FileManager.default.removeItem(at: url) }
        writer = nil
        videoInput = nil
        audioInput = nil
        adaptor = nil
        url = nil
        session = nil
        cameraInput = nil
        micInput = nil
    }

    /// Камера нужной стороны.
    private static func cameraInput(front: Bool) -> AVCaptureDeviceInput? {
        let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: front ? .front : .back)
        return device.flatMap { try? AVCaptureDeviceInput(device: $0) }
    }

    // MARK: - Кадры (на очереди)

    func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer, from connection: AVCaptureConnection) {
        guard let writer, writer.status == .writing else { return }
        let time = CMSampleBufferGetPresentationTimeStamp(sampleBuffer)
        if output === videoOutput {
            appendVideo(sampleBuffer, at: time, writer: writer)
        } else if firstTime != nil, let audioInput, audioInput.isReadyForMoreMediaData {
            audioInput.append(sampleBuffer)
        }
    }

    /// Кадр → квадрат по центру → запись.
    private func appendVideo(_ buffer: CMSampleBuffer, at time: CMTime, writer: AVAssetWriter) {
        guard let pixels = CMSampleBufferGetImageBuffer(buffer), let adaptor, let videoInput, videoInput.isReadyForMoreMediaData,
              let pool = adaptor.pixelBufferPool else { return }
        if firstTime == nil {
            writer.startSession(atSourceTime: time)
            firstTime = time
        }
        var target: CVPixelBuffer?
        guard CVPixelBufferPoolCreatePixelBuffer(nil, pool, &target) == kCVReturnSuccess, let target else { return }
        let image = CIImage(cvPixelBuffer: pixels)
        let extent = image.extent
        let crop = min(extent.width, extent.height)
        let scale = CGFloat(VideoNoteRecorder.side) / crop
        let square = image
            .cropped(to: CGRect(x: extent.midX - crop / 2, y: extent.midY - crop / 2, width: crop, height: crop))
            .transformed(by: CGAffineTransform(translationX: -(extent.midX - crop / 2), y: -(extent.midY - crop / 2)))
            .transformed(by: CGAffineTransform(scaleX: scale, y: scale))
        context.render(square, to: target)
        if adaptor.append(target, withPresentationTime: time) { lastTime = time }
    }
}
