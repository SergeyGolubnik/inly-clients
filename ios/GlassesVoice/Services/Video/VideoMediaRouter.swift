//
//  VideoMediaRouter.swift
//  Inly · Сервисы / Видео
//
//  Что делает: развозит кадры камеры между потоками видео — кадр камеры (поток захвата) идёт в источник WebRTC;
//  получатель меняется под своим замком, без прыжков на главный поток на каждый кадр.
//  Зачем: план 2026-10-17-video-calls (Ф3): видеосессия живёт на главном акторе, а кадры идут 15–30 раз в секунду
//  с чужого потока. Реле видео убрано (C-0029 Ф2) — кодер, нарезка и декодер реле в маршрутизаторе больше не нужны.
//  Связи: VideoCallSession (настраивает), VideoCameraFeed.
//

#if VIDEO_CALLS
import Foundation
import WebRTC

/// Маршрутизатор кадров видео.
final class VideoMediaRouter {
    /// Замок получателя.
    private let lock = NSLock()
    /// Источник WebRTC (транспорт webrtc) — держится сильной ссылкой (ERR-0255).
    private var source: RTCVideoSource?

    /// Кадры камеры — в WebRTC (`source`); nil — никуда.
    func route(source: RTCVideoSource?) {
        lock.withLock { self.source = source }
    }

    /// Кадр камеры (поток захвата).
    func camera(_ capturer: RTCVideoCapturer, didCapture frame: RTCVideoFrame) {
        // Получатель на сейчас.
        let source = lock.withLock { self.source }
        source?.capturer(capturer, didCapture: frame)
    }

    /// Всё выключить (конец звонка).
    func stop() {
        route(source: nil)
    }
}
#endif
