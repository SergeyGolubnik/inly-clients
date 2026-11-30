//
//  VideoPeerFactory.swift
//  Inly · Сервисы / Видео
//
//  Что делает: фабрика peer connection WebRTC только для видео — кодеки по умолчанию (H.264, VP8, VP9, AV1) и «немое»
//  аудиоустройство; перед созданием выключает собственный звук WebRTC.
//  Зачем: план «Общение» §4 / Ф12 (11.10, спайк 17.10): видео — отдельный peer connection без аудиотреков, звук звонка —
//  наш конвейер; одна точка создания, чтобы изоляцию звука нельзя было забыть.
//  Связи: VideoAudioIsolation, SilentAudioDevice, VideoLoopback (спайк); Ф13 — видеозвонок.
//

#if VIDEO_CALLS
import Foundation
import WebRTC

/// Фабрика видео WebRTC без звука.
enum VideoPeerFactory {
    /// TLS WebRTC (BoringSSL) готов — один раз на процесс.
    private static let sslReady: Bool = RTCInitializeSSL()

    /// Фабрика звонка: голос и видео в одном peer connection (ADR-015, C-0012). Звук ведёт штатное аудиоустройство
    /// WebRTC в ручном режиме: аудиосессию включает CallKit (`didActivate` → `CallAudioActivation`).
    static func makeForCall() -> RTCPeerConnectionFactory {
        _ = sslReady
        // Аудиосессия WebRTC: ручной режим, звук включается после активации CallKit.
        let session = RTCAudioSession.sharedInstance()
        session.useManualAudio = true
        return RTCPeerConnectionFactory(encoderFactory: RTCDefaultVideoEncoderFactory(),
                                        decoderFactory: RTCDefaultVideoDecoderFactory())
    }

    /// Новая фабрика без звука (петля видео): сначала изоляция звука, затем кодеки и «немое» аудиоустройство.
    static func make() -> RTCPeerConnectionFactory {
        _ = sslReady
        VideoAudioIsolation.apply()
        return RTCPeerConnectionFactory(encoderFactory: RTCDefaultVideoEncoderFactory(),
                                        decoderFactory: RTCDefaultVideoDecoderFactory(),
                                        audioDevice: SilentAudioDevice())
    }
}
#endif
