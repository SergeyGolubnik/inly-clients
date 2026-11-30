//
//  VideoFrameCounter.swift
//  Inly · Сервисы / Видео
//
//  Что делает: «экран» для принятого видеотрека — считает кадры и запоминает размер последнего.
//  Зачем: спайк Ф12 (17.10): проверить, что видео доходит, без вью на экране (юнит-тест и пульт читают цифры).
//  Кадры приходят на поток декодера WebRTC — счётчик под замком.
//  Связи: VideoLoopback (подключает к принятому треку), VideoLoopbackResult.
//

#if VIDEO_CALLS
import Foundation
import WebRTC

/// Счётчик принятых кадров.
final class VideoFrameCounter: NSObject, RTCVideoRenderer {
    /// Замок счётчика (кадры приходят на поток декодера).
    private let lock = NSLock()
    /// Кадров принято.
    private var count = 0
    /// Ширина последнего кадра.
    private var width: Int32 = 0
    /// Высота последнего кадра.
    private var height: Int32 = 0
    /// Когда пришёл первый кадр.
    private var firstAt: Date?

    /// Кадров принято на сейчас.
    var frames: Int { lock.withLock { count } }
    /// Размер последнего кадра.
    var size: (width: Int32, height: Int32) { lock.withLock { (width, height) } }
    /// Когда пришёл первый кадр (nil — ещё не было).
    var firstFrameAt: Date? { lock.withLock { firstAt } }

    /// Размер видео изменился — не нужен (размер берётся из кадра).
    func setSize(_ size: CGSize) {}

    /// Кадр пришёл (поток декодера).
    func renderFrame(_ frame: RTCVideoFrame?) {
        guard let frame else { return }
        lock.withLock {
            count += 1
            width = frame.width
            height = frame.height
            if firstAt == nil { firstAt = Date() }
        }
    }
}
#endif
