//
//  VideoCameraFeed.swift
//  Inly · Сервисы / Видео
//
//  Что делает: камера видеозвонка — один захват `RTCCameraVideoCapturer` (без своей аудиосессии) и «тройник» кадров:
//  в источник WebRTC и в превью своей камеры; фронтальная / основная, формат ближе к 640×480.
//  Зачем: план 2026-10-17-video-calls (Ф3): камера живёт всё время звонка и не перезапускается при включении видео;
//  аудиосессию ведёт звук звонка (`WebRTCCallAudio`), камера её не трогает.
//  Связи: VideoCallSession, VideoRendererHub (превью), VideoTuning.
//

#if VIDEO_CALLS
import AVFoundation
import WebRTC

/// Камера видеозвонка с раздачей кадров.
final class VideoCameraFeed: NSObject, RTCVideoCapturerDelegate {
    /// Куда везти кадры камеры (источник WebRTC); ставит видеосессия до запуска.
    var router: VideoMediaRouter?
    /// Превью своей камеры.
    let preview: VideoRendererHub
    /// Захват камеры.
    private let capturer = RTCCameraVideoCapturer()
    /// Сейчас фронтальная.
    private(set) var usesFront = true
    /// Захват идёт.
    private(set) var isRunning = false
    #if DEBUG
    /// Синтетические кадры вместо камеры (симулятор без камеры — сквозная проверка видео на двух симуляторах).
    private var synthetic: SyntheticFrameCapturer?
    #endif

    /// Камера с превью в `preview`.
    init(preview: VideoRendererHub) {
        self.preview = preview
        super.init()
        capturer.delegate = self
        // Только видео: общая аудиосессия остаётся нетронутой (ADR-0042).
        capturer.captureSession.automaticallyConfiguresApplicationAudioSession = false
    }

    /// Запускает камеру (`front` — фронтальная); false — нет камеры, формата или запуск не удался.
    func start(front: Bool) async -> Bool {
        #if DEBUG
        if RTCCameraVideoCapturer.captureDevices().isEmpty {
            // Камеры нет (симулятор): синтетические кадры через тот же «тройник».
            let synthetic = SyntheticFrameCapturer(source: self)
            synthetic.start()
            self.synthetic = synthetic
            isRunning = true
            return true
        }
        #endif
        guard let device = RTCCameraVideoCapturer.captureDevices().first(where: { $0.position == (front ? .front : .back) })
                ?? RTCCameraVideoCapturer.captureDevices().first,
              let format = Self.format(for: device) else { return false }
        // Частота: не выше 30 и не выше формата.
        let fps = min(VideoTuning.cameraFrameRate, Int(format.videoSupportedFrameRateRanges.map(\.maxFrameRate).max() ?? 30))
        // Ошибка запуска (nil — запущена).
        let error: Error? = await withCheckedContinuation { done in
            capturer.startCapture(with: device, format: format, fps: fps) { done.resume(returning: $0) }
        }
        usesFront = device.position == .front
        isRunning = error == nil
        return isRunning
    }

    /// Останавливает камеру.
    func stop() async {
        guard isRunning else { return }
        isRunning = false
        #if DEBUG
        if let synthetic {
            synthetic.stop()
            self.synthetic = nil
            return
        }
        #endif
        await withCheckedContinuation { (done: CheckedContinuation<Void, Never>) in capturer.stopCapture { done.resume() } }
    }

    /// Кадр камеры — всем получателям (поток захвата).
    func capturer(_ capturer: RTCVideoCapturer, didCapture frame: RTCVideoFrame) {
        preview.renderFrame(frame)
        router?.camera(capturer, didCapture: frame)
    }

    /// Формат камеры ближе всего к 640×480.
    private static func format(for device: AVCaptureDevice) -> AVCaptureDevice.Format? {
        RTCCameraVideoCapturer.supportedFormats(for: device).min { lhs, rhs in
            // Размеры форматов.
            let a = CMVideoFormatDescriptionGetDimensions(lhs.formatDescription)
            let b = CMVideoFormatDescriptionGetDimensions(rhs.formatDescription)
            return abs(Int(a.width) - VideoTuning.cameraWidth) + abs(Int(a.height) - VideoTuning.cameraHeight)
                < abs(Int(b.width) - VideoTuning.cameraWidth) + abs(Int(b.height) - VideoTuning.cameraHeight)
        }
    }
}
#endif
