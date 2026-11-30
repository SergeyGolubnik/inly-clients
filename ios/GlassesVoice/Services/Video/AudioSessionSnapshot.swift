//
//  AudioSessionSnapshot.swift
//  Inly · Сервисы / Видео
//
//  Что делает: снимок общей аудиосессии — категория, режим, параметры и выходы маршрута.
//  Зачем: спайк Ф12 (17.10): доказать, что видео WebRTC не меняет аудиосессию звонка (`WebRTCCallAudio`)
//  (снимок до и после петли видео должен совпасть).
//  Связи: VideoLoopback, VideoLoopbackResult; VideoLoopbackTests.
//

#if VIDEO_CALLS
import AVFoundation

/// Снимок аудиосессии.
struct AudioSessionSnapshot: Equatable {
    /// Категория.
    let category: String
    /// Режим.
    let mode: String
    /// Параметры категории (биты).
    let options: UInt
    /// Типы портов выхода маршрута.
    let outputs: [String]

    /// Снимок текущей аудиосессии.
    static func current() -> AudioSessionSnapshot {
        // Общая аудиосессия приложения.
        let session = AVAudioSession.sharedInstance()
        return AudioSessionSnapshot(category: session.category.rawValue, mode: session.mode.rawValue,
                                    options: session.categoryOptions.rawValue,
                                    outputs: session.currentRoute.outputs.map(\.portType.rawValue))
    }
}
#endif
