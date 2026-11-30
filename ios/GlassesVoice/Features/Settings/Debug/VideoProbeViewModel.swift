//
//  VideoProbeViewModel.swift
//  Inly · Настройки: разделы разработчика (DEBUG)
//
//  Что делает: проба видео WebRTC — петля камера → отправитель → получатель 5 с и итог строкой (кадры, размер, время
//  соединения и первого кадра, не изменилась ли аудиосессия).
//  Зачем: спайк Ф12 плана «Общение» (17.10): проверка на iPhone пультом — итог читается из дерева экрана.
//  Связи: VideoLoopback, VideoLoopbackResult, DeveloperVideoProbeSection.
//

#if DEBUG && VIDEO_CALLS
import Foundation
import Observation

/// Модель пробы видео.
@MainActor
@Observable
final class VideoProbeViewModel {
    /// Секунд видео в пробе.
    static let seconds: TimeInterval = 5
    /// Проба идёт.
    private(set) var isRunning = false
    /// Итог последней пробы (по-английски — отладочный экран).
    private(set) var resultText = "not run"

    /// Модель без пробы.
    init() {}

    /// Запускает петлю с камерой `camera` (иначе — синтетические кадры).
    func run(camera: Bool) {
        guard !isRunning else { return }
        isRunning = true
        resultText = "running…"
        Task {
            // Итог петли.
            let result = await VideoLoopback().run(source: camera ? .camera : .synthetic, seconds: Self.seconds)
            resultText = Self.text(result)
            isRunning = false
        }
    }

    /// Итог строкой.
    static func text(_ result: VideoLoopbackResult) -> String {
        // Секунды с двумя знаками или «—».
        let seconds = { (value: Double?) in value.map { String(format: "%.2f s", $0) } ?? "—" }
        return "frames \(result.framesReceived) · \(result.width)x\(result.height) · ICE \(seconds(result.connectSeconds))"
            + " · first frame \(seconds(result.firstFrameSeconds)) · audio session \(result.audioUnchanged ? "unchanged" : "CHANGED")"
            + " · isolated \(result.audioIsolated ? "yes" : "NO")" + (result.failure.map { " · failure: \($0)" } ?? "")
            + " · \(result.stats)"
    }
}
#endif
