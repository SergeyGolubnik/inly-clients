//
//  VideoRendererHub.swift
//  Inly · Сервисы / Видео
//
//  Что делает: раздаёт кадры одного источника (видеотрек собеседника, декодер реле или своя камера) всем
//  подключённым «экранам» (`RTCMTLVideoView` из кита); первый кадр после сброса — сигнал «видео пошло».
//  Зачем: план 2026-10-17-video-calls (Ф3/Ф5): экран один, а кадры приходят то из WebRTC, то из декодера реле;
//  хаб — `RTCVideoRenderer`, который держится сильной ссылкой (обёртки WebRTC снимают «экраны» при освобождении, ERR-0255).
//  Связи: VideoRenderTarget (для экрана), VideoCallSession, VideoCameraFeed, InlyVideoSurface.
//

#if VIDEO_CALLS
import UIKit
import WebRTC

/// Раздача кадров «экранам».
final class VideoRendererHub: NSObject, RTCVideoRenderer {
    /// Первый кадр после `resetFirstFrame()` (главный поток).
    var onFirstFrame: (() -> Void)?
    /// Замок списка «экранов» (кадры — с потока декодера/камеры).
    private let lock = NSLock()
    /// Подключённые «экраны».
    private var renderers: [RTCVideoRenderer] = []
    /// Последний размер кадра (новому «экрану» — сразу).
    private var size: CGSize = .zero
    /// Кадр после сброса уже был.
    private var sawFrame = false

    /// Подключить вью-«экран».
    func attach(_ view: UIView) {
        guard let renderer = view as? RTCVideoRenderer else { return }
        // Размер для нового «экрана».
        let current = lock.withLock { () -> CGSize in
            if !renderers.contains(where: { $0 === renderer }) { renderers.append(renderer) }
            return size
        }
        if current != .zero { renderer.setSize(current) }
    }

    /// Отключить вью-«экран».
    func detach(_ view: UIView) {
        lock.withLock { renderers.removeAll { $0 === view } }
    }

    /// Ждать первый кадр заново (камера собеседника выключилась или сменился транспорт).
    func resetFirstFrame() {
        lock.withLock { sawFrame = false }
    }

    /// Размер кадра изменился — всем «экранам».
    func setSize(_ size: CGSize) {
        // «Экраны» на сейчас.
        let targets = lock.withLock { () -> [RTCVideoRenderer] in
            self.size = size
            return renderers
        }
        DispatchQueue.main.async { targets.forEach { $0.setSize(size) } }
    }

    /// Кадр — всем «экранам» (поток декодера или камеры).
    func renderFrame(_ frame: RTCVideoFrame?) {
        guard let frame else { return }
        // «Экраны» и первый ли это кадр.
        let (targets, first) = lock.withLock { () -> ([RTCVideoRenderer], Bool) in
            defer { sawFrame = true }
            return (renderers, !sawFrame)
        }
        targets.forEach { $0.renderFrame(frame) }
        if first { DispatchQueue.main.async { [weak self] in self?.onFirstFrame?() } }
    }

    /// Отключить все «экраны» (конец звонка).
    func clear() {
        lock.withLock { renderers.removeAll() }
    }
}

/// Хаб — источник для экрана (соответствие в расширении: иначе весь хаб стал бы главным актором, а кадры идут с
/// потоков декодера и камеры).
extension VideoRendererHub: VideoRenderTarget {}
#endif
