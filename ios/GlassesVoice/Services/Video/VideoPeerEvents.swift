//
//  VideoPeerEvents.swift
//  Inly · Сервисы / Видео
//
//  Что делает: делегат peer connection видеозвонка — события WebRTC (свой кандидат ICE, состояние ICE, принятый
//  видеотрек) переводит в перечисление и отдаёт на главный поток.
//  Зачем: план 2026-10-17-video-calls (Ф3): WebRTC зовёт делегата на своём потоке сигналинга, а видеосессия живёт на
//  главном акторе (как CallEngine).
//  Связи: VideoCallSession (подписчик).
//

#if VIDEO_CALLS
import Foundation
import WebRTC

/// Делегат peer connection: события — на главный поток.
final class VideoPeerEvents: NSObject, RTCPeerConnectionDelegate {
    /// Событие peer connection.
    enum Event {
        /// Свой кандидат ICE — собеседнику.
        case candidate(RTCIceCandidate)
        /// Состояние ICE.
        case ice(RTCIceConnectionState)
        /// Принят видеотрек собеседника.
        case track(RTCVideoTrack)
    }

    /// Получатель событий (главный поток).
    var onEvent: (@MainActor (Event) -> Void)?

    /// Событие — на главный поток.
    private func emit(_ event: Event) {
        Task { @MainActor [weak self] in self?.onEvent?(event) }
    }

    /// Свой кандидат ICE.
    func peerConnection(_ peerConnection: RTCPeerConnection, didGenerate candidate: RTCIceCandidate) {
        emit(.candidate(candidate))
    }

    /// Состояние ICE.
    func peerConnection(_ peerConnection: RTCPeerConnection, didChange newState: RTCIceConnectionState) {
        emit(.ice(newState))
    }

    /// Принят трек: видеотрек — сессии (она держит обёртку сильной ссылкой, ERR-0255).
    func peerConnection(_ peerConnection: RTCPeerConnection, didAdd rtpReceiver: RTCRtpReceiver, streams mediaStreams: [RTCMediaStream]) {
        guard let track = rtpReceiver.track as? RTCVideoTrack else { return }
        emit(.track(track))
    }

    /// Сигналинг сменился — не нужен.
    func peerConnection(_ peerConnection: RTCPeerConnection, didChange stateChanged: RTCSignalingState) {}
    /// Поток добавлен (Plan B) — не используется.
    func peerConnection(_ peerConnection: RTCPeerConnection, didAdd stream: RTCMediaStream) {}
    /// Поток удалён (Plan B) — не используется.
    func peerConnection(_ peerConnection: RTCPeerConnection, didRemove stream: RTCMediaStream) {}
    /// Нужны переговоры — предложение делает сессия сама (только звонящий).
    func peerConnectionShouldNegotiate(_ peerConnection: RTCPeerConnection) {}
    /// Сбор кандидатов — trickle, ждать не нужно.
    func peerConnection(_ peerConnection: RTCPeerConnection, didChange newState: RTCIceGatheringState) {}
    /// Кандидаты удалены — не нужно.
    func peerConnection(_ peerConnection: RTCPeerConnection, didRemove candidates: [RTCIceCandidate]) {}
    /// Канал данных — не используется.
    func peerConnection(_ peerConnection: RTCPeerConnection, didOpen dataChannel: RTCDataChannel) {}
}
#endif
