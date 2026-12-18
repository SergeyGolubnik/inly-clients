//
//  GroupCallRoomEvents.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: делегат комнаты LiveKit — события с очередей SDK переводит в простые события на главном акторе:
//  участник вошёл, вышел, связь потеряна, что-то изменилось (говорит, микрофон, камера, ключ).
//  Зачем: менеджер звонка живёт на главном акторе и не знает про 40 методов `RoomDelegate`.
//  Связи: GroupCallManager.
//

import Foundation
import LiveKit

/// События комнаты для менеджера звонка.
final class GroupCallRoomEvents: RoomDelegate, @unchecked Sendable {
    /// Событие.
    enum Event: Equatable {
        /// Участник вошёл (identity).
        case joined(String)
        /// Участник вышел (identity).
        case left(String)
        /// Сервер отключил меня или закрыл комнату, в том числе при недоступном сокете Inly.
        case revoked
        /// Связь с комнатой потеряна не по моей воле.
        case lost
        /// Изменилось состояние участников (перерисовать).
        case changed
    }

    /// Получатель на главном акторе.
    private let handler: @MainActor (Event) -> Void

    /// Делегат с получателем.
    init(handler: @escaping @MainActor (Event) -> Void) {
        self.handler = handler
    }

    /// Передать событие на главный актор.
    private func emit(_ event: Event) {
        Task { @MainActor [handler] in handler(event) }
    }

    /// Участник вошёл.
    func room(_ room: Room, participantDidConnect participant: RemoteParticipant) {
        if let id = participant.identity?.stringValue { emit(.joined(id)) }
    }

    /// Участник вышел.
    func room(_ room: Room, participantDidDisconnect participant: RemoteParticipant) {
        if let id = participant.identity?.stringValue { emit(.left(id)) }
    }

    /// Комната отключилась.
    func room(_ room: Room, didDisconnectWithError error: LiveKitError?) {
        emit(Self.disconnectEvent(for: error?.type))
    }

    /// Штатный отзыв доступа и обрыв сети по-разному завершают окно звонка.
    static func disconnectEvent(for reason: LiveKitErrorType?) -> Event {
        reason == .duplicateIdentity || reason == .participantRemoved || reason == .roomDeleted ? .revoked : .lost
    }

    /// Кто говорит.
    func room(_ room: Room, didUpdateSpeakingParticipants participants: [Participant]) { emit(.changed) }

    /// Дорожка выключена или включена.
    func room(_ room: Room, participant: Participant, trackPublication: TrackPublication, didUpdateIsMuted isMuted: Bool) { emit(.changed) }

    /// Участник опубликовал дорожку.
    func room(_ room: Room, participant: RemoteParticipant, didPublishTrack publication: RemoteTrackPublication) { emit(.changed) }

    /// Участник убрал дорожку.
    func room(_ room: Room, participant: RemoteParticipant, didUnpublishTrack publication: RemoteTrackPublication) { emit(.changed) }

    /// Подписка на дорожку (видео пришло).
    func room(_ room: Room, participant: RemoteParticipant, didSubscribeTrack publication: RemoteTrackPublication) { emit(.changed) }

    /// Состояние шифрования дорожки.
    func room(_ room: Room, trackPublication: TrackPublication, didUpdateE2EEState state: E2EEState) {
        if state != .ok {
            let line = "звонок группы: шифрование \(trackPublication.kind) — \(state.rawValue)" // журнал
            Task { @MainActor in AppLog.shared.note(.talk, line) }
        }
        emit(.changed)
    }
}
