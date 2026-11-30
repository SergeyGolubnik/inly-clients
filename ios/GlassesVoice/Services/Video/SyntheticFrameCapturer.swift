//
//  SyntheticFrameCapturer.swift
//  Inly · Сервисы / Видео
//
//  Что делает: источник видео без камеры — кадры NV12 заданного размера с меняющейся яркостью, с заданной частотой.
//  Зачем: спайк Ф12 (17.10): петля видео проверяется юнит-тестом на симуляторе, где камеры нет.
//  Связи: VideoLoopback (`.synthetic`); VideoLoopbackTests.
//

#if VIDEO_CALLS
import CoreVideo
import Foundation
import WebRTC

/// Синтетический источник кадров.
final class SyntheticFrameCapturer {
    /// Захват WebRTC, от имени которого кадры уходят источнику.
    private let capturer: RTCVideoCapturer
    /// Получатель кадров: источник видео (петля спайка) или камера звонка на симуляторе (VideoCameraFeed).
    private let source: RTCVideoCapturerDelegate
    /// Ширина кадра.
    private let width: Int
    /// Высота кадра.
    private let height: Int
    /// Кадров в секунду.
    private let fps: Int
    /// Очередь таймера.
    private let queue = DispatchQueue(label: "sova.video.synthetic")
    /// Таймер кадров.
    private var timer: DispatchSourceTimer?
    /// Номер следующего кадра.
    private var index = 0

    /// Источник кадров `width`×`height` с частотой `fps` для `source`.
    init(source: RTCVideoCapturerDelegate, width: Int = 640, height: Int = 360, fps: Int = 15) {
        self.source = source
        self.capturer = RTCVideoCapturer(delegate: source)
        self.width = width
        self.height = height
        self.fps = fps
    }

    /// Начинает слать кадры.
    func start() {
        // Таймер на своей очереди.
        let timer = DispatchSource.makeTimerSource(queue: queue)
        timer.schedule(deadline: .now(), repeating: .milliseconds(1000 / max(fps, 1)))
        timer.setEventHandler { [weak self] in self?.emit() }
        timer.resume()
        self.timer = timer
    }

    /// Останавливает кадры.
    func stop() {
        timer?.cancel()
        timer = nil
    }

    /// Шлёт один кадр источнику.
    private func emit() {
        guard let buffer = makePixelBuffer(luma: UInt8((index * 4) % 200 + 30)) else { return }
        index += 1
        // Кадр WebRTC с текущим временем.
        let frame = RTCVideoFrame(buffer: RTCCVPixelBuffer(pixelBuffer: buffer), rotation: ._0,
                                  timeStampNs: Int64(DispatchTime.now().uptimeNanoseconds))
        source.capturer(capturer, didCapture: frame)
    }

    /// Буфер NV12 (IOSurface — для аппаратного кодера) с яркостью `luma` и серым цветом.
    private func makePixelBuffer(luma: UInt8) -> CVPixelBuffer? {
        // Свойства буфера.
        let attributes: [CFString: Any] = [kCVPixelBufferIOSurfacePropertiesKey: [:] as CFDictionary]
        // Новый буфер.
        var buffer: CVPixelBuffer?
        guard CVPixelBufferCreate(kCFAllocatorDefault, width, height, kCVPixelFormatType_420YpCbCr8BiPlanarFullRange,
                                  attributes as CFDictionary, &buffer) == kCVReturnSuccess, let buffer else { return nil }
        CVPixelBufferLockBaseAddress(buffer, [])
        defer { CVPixelBufferUnlockBaseAddress(buffer, []) }
        for plane in 0..<CVPixelBufferGetPlaneCount(buffer) {
            guard let base = CVPixelBufferGetBaseAddressOfPlane(buffer, plane) else { continue }
            // Байт плоскости: яркость или нейтральный цвет.
            let value: Int32 = plane == 0 ? Int32(luma) : 128
            memset(base, value, CVPixelBufferGetBytesPerRowOfPlane(buffer, plane) * CVPixelBufferGetHeightOfPlane(buffer, plane))
        }
        return buffer
    }
}
#endif
