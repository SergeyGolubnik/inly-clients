//
//  GroupCallManager.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: групповой звонок на LiveKit (C-0071, ADR-078): вход по токену сервера, наш TURN, E2EE кадров ключом
//  каждого участника (рассылка `call_key`, смена при выходе участника), микрофон, камера, динамик; идущие звонки групп —
//  по кадрам `group_call` / `group_call_ended`; строка журнала «был в звонке» в ленту группы.
//  Зачем: одна точка для экранов (Ф6), звона через CallKit и пушей; LiveKit наружу не торчит, кроме видеодорожек.
//  Как на Android GroupCallManager.kt; отличие — индекс ключа меняет публичный `setCurrentKeyIndex` SDK, а звук под
//  CallKit включается только между `didActivate` и `didDeactivate` (рецепт SDK: ручная аудиосессия).
//  Связи: GroupCallsBackend, GroupCallKeyChannel, GroupCallKeyRing, GroupCallRoomEvents, GroupCallRinger (CallKit).
//

import AVFoundation
import Foundation
import LiveKit

/// Групповые звонки устройства.
@MainActor
@Observable
final class GroupCallManager {
    /// Фаза моего звонка.
    enum Phase: Equatable {
        /// Не в звонке.
        case idle
        /// Сервер и комната.
        case connecting
        /// В комнате.
        case live
        /// Закончился (ошибка — в `error`).
        case ended
    }

    /// Участник комнаты (кроме меня).
    struct Participant: Equatable, Identifiable {
        /// Участник комнаты `<member_id>:<device_no>`.
        let identity: String
        /// Участник группы (member_id).
        let memberID: String
        /// Говорит сейчас.
        var speaking = false
        /// Микрофон включён.
        var micOn = false
        /// Камера включена.
        var cameraOn = false
        /// Его ключ кадров у меня есть (иначе — «подключается…»).
        var secured = false
        /// Id для списков.
        var id: String { identity }
    }

    /// Ошибка «звонок закончился» (кадр `group_call_ended`).
    static let endedError = "group_call_ended"
    /// Ошибка «не подключились к комнате».
    static let connectError = "connect"
    /// Сколько ключей держать до входа в комнату.
    private static let earlyLimit = 64

    /// Фаза.
    private(set) var phase: Phase = .idle
    /// Мой звонок.
    private(set) var call: GroupCallInfo?
    /// Моя identity в комнате.
    private(set) var identity: String?
    /// Участники комнаты, кроме меня (по identity).
    private(set) var participants: [Participant] = []
    /// Мой микрофон.
    private(set) var micOn = false
    /// Моя камера.
    private(set) var cameraOn = false
    /// Звук в динамик.
    private(set) var speakerOn = false
    /// Код ошибки конца (`group_call_full`, `connect`, …); nil — без ошибки.
    private(set) var error: String?
    /// Идущие звонки групп: id группы → звонок (баннер «Идёт звонок»).
    private(set) var active: [String: GroupCallInfo] = [:]
    /// Комната LiveKit (видеодорожки для экрана); nil — не в звонке.
    private(set) var room: Room?

    /// Подключаюсь или в звонке.
    var busy: Bool { phase == .connecting || phase == .live }

    /// Звон звонка надо погасить: id и почему (`.ringTimeout` — звонок кончился, не вошёл; `.answeredElsewhere`;
    /// `.declined` — отказ здесь).
    var onRingStop: ((String, CallEndReason) -> Void)?
    /// Звонок кончился для меня (выход, конец, обрыв): CallKit закрывает системный звонок.
    var onLeft: ((String) -> Void)?
    /// Строка журнала (был в звонке) — в журнал звонков, ключ чата `g:<группа>`.
    var onJournal: ((RecentCall) -> Void)?

    /// Сервер.
    private let backend: GroupCallsBackend
    /// Ключи через шифрованные сообщения.
    private let keys: GroupCallKeyChannel
    /// Часы.
    private let now: () -> Date
    /// Ключи этого звонка.
    private var ring: GroupCallKeyRing?
    /// Ключи кадров для LiveKit.
    private var provider: BaseKeyProvider?
    /// События комнаты.
    private var events: GroupCallRoomEvents?
    /// Ключи, пришедшие до входа в комнату (новичок узнаёт их раньше, чем LiveKit подключился).
    private var early: [GroupCallKey] = []
    /// С какого момента я в комнате (для журнала).
    private var liveSince: Date?
    /// Звук ведёт CallKit (`didActivate`/`didDeactivate`); false — LiveKit настраивает аудиосессию сам.
    private var systemAudio = false
    /// Аудиосессия CallKit сейчас включена.
    private var audioActive = false

    /// Менеджер с сервером и каналом ключей.
    init(backend: GroupCallsBackend, keys: GroupCallKeyChannel, now: @escaping () -> Date = Date.init) {
        self.backend = backend
        self.keys = keys
        self.now = now
        keys.onKey = { [weak self] key in self?.receive(key) }
    }

    // MARK: - Вход и выход

    /// Начать звонок в группе или войти в идущий; `systemAudio` — звук ведёт CallKit.
    func start(groupID: String, video: Bool, systemAudio: Bool = false) async -> Bool {
        await enter(video: video, systemAudio: systemAudio) { [backend] in
            try await backend.start(groupID: groupID, clientID: UUID().uuidString.lowercased(), video: video)
        }
    }

    /// Войти в звонок (баннер, ответ на звон).
    func join(callID: String, video: Bool, systemAudio: Bool = false) async -> Bool {
        await enter(video: video, systemAudio: systemAudio) { [backend] in try await backend.join(callID: callID) }
    }

    /// Отклонить звон (гаснет на других моих устройствах).
    func decline(callID: String) async {
        onRingStop?(callID, .declined)
        await backend.decline(callID: callID)
    }

    /// Выйти из звонка.
    func leave() async {
        guard busy, let callID = close(.ended, error: nil) else { return }
        await backend.leave(callID: callID)
    }

    /// Окно звонка закрыто после конца: снова «не в звонке».
    func dismissEnded() {
        guard phase == .ended else { return }
        phase = .idle
        call = nil
        identity = nil
        error = nil
    }

    // MARK: - Микрофон, камера, звук

    /// Микрофон.
    func setMicrophone(_ on: Bool) {
        guard let room else { return }
        Task { @MainActor [weak self] in
            do {
                _ = try await room.localParticipant.setMicrophone(enabled: on)
            } catch {
                AppLog.shared.note(.talk, "звонок группы: микрофон не переключился (\(error.localizedDescription))")
            }
            self?.snapshot()
        }
    }

    /// Камера.
    func setCamera(_ on: Bool) {
        guard let room else { return }
        Task { @MainActor [weak self] in
            _ = try? await room.localParticipant.setCamera(enabled: on)
            self?.snapshot()
        }
    }

    /// Передняя ↔ задняя камера.
    func switchCamera() {
        guard let track = room?.localParticipant.firstCameraVideoTrack as? LocalVideoTrack,
              let capturer = track.capturer as? CameraCapturer else { return }
        Task { _ = try? await capturer.switchCameraPosition() }
    }

    /// Динамик ↔ трубка (видеозвонок начинается с динамика).
    func setSpeaker(_ on: Bool) {
        speakerOn = on
        if systemAudio {
            guard audioActive else { return }
            try? AVAudioSession.sharedInstance().overrideOutputAudioPort(on ? .speaker : .none)
        } else {
            AudioManager.shared.isSpeakerOutputPreferred = on
        }
    }

    /// Видеодорожка участника (`nil` — моя); нет камеры или не в звонке — nil.
    func videoTrack(identity: String?) -> VideoTrack? {
        guard let room else { return nil }
        guard let identity else { return room.localParticipant.firstCameraVideoTrack }
        return room.remoteParticipants.values.first { $0.identity?.stringValue == identity }?.firstCameraVideoTrack
    }

    // MARK: - CallKit

    /// CallKit включил аудиосессию звонка: звук LiveKit можно запускать.
    func audioActivated() {
        guard systemAudio else { return }
        audioActive = true
        do { try AudioManager.shared.setEngineAvailability(.default) } catch {
            AppLog.shared.note(.audio, "звонок группы: звук не включился (\(error.localizedDescription))")
        }
        if speakerOn { try? AVAudioSession.sharedInstance().overrideOutputAudioPort(.speaker) }
    }

    /// CallKit выключил аудиосессию: звук LiveKit останавливается.
    func audioDeactivated() {
        guard systemAudio else { return }
        audioActive = false
        try? AudioManager.shared.setEngineAvailability(.none)
    }

    // MARK: - Кадры и баннер

    /// Звонок группы при открытии чата (`GET …/calls/active`).
    func refreshActive(groupID: String) async {
        let previous = active[groupID]
        do {
            let latest = try await backend.active(groupID: groupID)
            // За время запроса мог прийти более свежий кадр сокета.
            guard active[groupID] == previous else { return }
            active[groupID] = latest?.ended == true ? nil : latest
        } catch {
            // Ошибка сети не означает, что комнату закрыли.
        }
    }

    /// Кадр `group_call`: звонок начался или сменился состав.
    func onCall(_ info: GroupCallInfo) {
        if info.ended { return onEnded(groupID: info.groupID, callID: info.id) }
        active[info.groupID] = info
        if call?.id == info.id { call = info }
    }

    /// Кадр `group_call_ended` (или пуш): звонок закончился.
    func onEnded(groupID: String, callID: String) {
        if active[groupID]?.id == callID { active[groupID] = nil }
        onRingStop?(callID, .ringTimeout)
        if ring?.callID == callID || (phase == .connecting && call?.id == callID) { _ = close(.ended, error: Self.endedError) }
    }

    /// Кадр `call_answered_elsewhere` с id группового звонка: звон здесь гасится.
    func onAnsweredElsewhere(callID: String) {
        onRingStop?(callID, .answeredElsewhere)
    }

    // MARK: - Комната

    /// Вход: билет сервера, затем комната; false — не вышло (`error` — почему).
    private func enter(video: Bool, systemAudio: Bool, _ request: () async throws -> GroupCallJoin) async -> Bool {
        guard !busy else {
            AppLog.shared.note(.talk, "звонок группы: уже в звонке (\(phase))")
            return false
        }
        phase = .connecting
        call = nil
        identity = nil
        error = nil
        participants = []
        early = []
        let join: GroupCallJoin
        do {
            join = try await request()
        } catch {
            self.error = (error as? GroupCallError)?.code ?? GroupCallError.network.code
            phase = .ended
            AppLog.shared.note(.talk, "звонок группы: сервер не пустил (\(self.error ?? "?"))")
            return false
        }
        guard phase == .connecting else {
            AppLog.shared.note(.talk, "звонок группы: вход прерван (\(phase))")
            return false
        }
        active[join.call.groupID] = join.call
        call = join.call
        identity = join.identity
        if await connect(join, video: video, systemAudio: systemAudio) { return true }
        _ = close(.ended, error: Self.connectError)
        await backend.leave(callID: join.call.id)
        return false
    }

    /// Подключение к комнате LiveKit; false — не вышло (закрывает вызывающий).
    private func connect(_ join: GroupCallJoin, video: Bool, systemAudio: Bool) async -> Bool {
        let keyRing = GroupCallKeyRing(groupID: join.call.groupID, callID: join.call.id, identity: join.identity)
        ring = keyRing
        // Ключ по участнику: режим — только конструктором; материал — base64 из `k` (как Android).
        let keyProvider = BaseKeyProvider(isSharedKey: false)
        provider = keyProvider
        keyProvider.setKey(key: keyRing.mine.material, participantId: keyRing.identity, index: Int32(keyRing.mine.index))
        for key in early where keyRing.accept(key) { apply(key) }
        early = []
        configureAudio(systemAudio: systemAudio, video: video)
        let observer = GroupCallRoomEvents { [weak self] event in self?.onRoom(event) }
        events = observer
        let created = Room(delegate: observer, roomOptions: RoomOptions(adaptiveStream: true, dynacast: true,
                                                                        encryptionOptions: EncryptionOptions(keyProvider: keyProvider)))
        room = created
        let ice = join.iceServers.map { IceServer(urls: $0.urls, username: $0.username, credential: $0.credential) }
        do {
            try await created.connect(url: join.url, token: join.token, connectOptions: ConnectOptions(iceServers: ice))
        } catch {
            AppLog.shared.note(.talk, "звонок группы: комната не подключилась (\(error.localizedDescription))")
            return false
        }
        guard room === created else { return false }
        phase = .live
        liveSince = now()
        snapshot()
        AppLog.shared.note(.talk, "звонок группы: в комнате, участников \(created.remoteParticipants.count)")
        await send(keyRing.mine, to: GroupCallKeyRing.recipients(identities(created), me: keyRing.identity))
        // Микрофон и камера — после входа: первый раз iOS спрашивает разрешение, ключи и состав не ждут ответа.
        Task { @MainActor [weak self] in
            do {
                _ = try await created.localParticipant.setMicrophone(enabled: true)
            } catch {
                AppLog.shared.note(.talk, "звонок группы: микрофон не включился (\(error.localizedDescription))")
            }
            if video { _ = try? await created.localParticipant.setCamera(enabled: true) }
            self?.snapshot()
        }
        return true
    }

    /// Аудиосессия: под CallKit — вручную (движок звука ждёт `didActivate`), иначе — LiveKit сам.
    private func configureAudio(systemAudio: Bool, video: Bool) {
        self.systemAudio = systemAudio
        audioActive = false
        speakerOn = video
        AudioManager.shared.audioSession.isAutomaticConfigurationEnabled = !systemAudio
        AudioManager.shared.isSpeakerOutputPreferred = video
        try? AudioManager.shared.setEngineAvailability(systemAudio ? .none : .default)
    }

    /// Закрывает комнату; возвращает id звонка, если он был.
    @discardableResult
    private func close(_ next: Phase, error: String?) -> String? {
        let callID = ring?.callID ?? call?.id
        noteJournal()
        if let room {
            events?.muted = true
            Task { await room.disconnect() }
        }
        room = nil
        events = nil
        provider = nil
        ring = nil
        early = []
        if callID != nil || phase != .idle {
            phase = next
            participants = []
            micOn = false
            cameraOn = false
            self.error = error
        }
        if let callID { onLeft?(callID) }
        return callID
    }

    /// Строка «Звонок · N мин» в ленте группы (локально, group-calls.md § Лента): был в комнате.
    private func noteJournal() {
        guard let since = liveSince, let call else { return }
        liveSince = nil
        let me = identity.map(groupCallMember)
        onJournal?(RecentCall(id: call.id, outgoing: call.startedBy == me, viaLink: false, contactID: GroupChat.key(call.groupID),
                              createdAt: since, answeredAt: since, endedAt: now(), endReason: .hangupCaller))
    }

    /// Событие комнаты.
    private func onRoom(_ event: GroupCallRoomEvents.Event) {
        switch event {
        case .joined(let who):
            // Новичку — мой текущий ключ (group-calls.md, шаг 2).
            if let mine = ring?.mine { Task { await send(mine, to: [groupCallMember(who)]) } }
        case .left(let who):
            rotate(after: who)
        case .lost:
            guard room != nil, let callID = close(.ended, error: Self.connectError) else { return }
            Task { await backend.leave(callID: callID) }
            return
        case .changed:
            break
        }
        snapshot()
    }

    /// Участник ушёл: мой новый ключ `i + 1` — оставшимся, через 1 с шифрование переключается на него (ушедший новые
    /// кадры не расшифрует; старый индекс у получателей ещё в кольце).
    private func rotate(after who: String) {
        guard let keyRing = ring, let keyProvider = provider, let room else { return }
        keyRing.forget(who)
        let next = keyRing.rotate()
        Task { @MainActor [weak self] in
            guard let self else { return }
            await self.send(next, to: GroupCallKeyRing.recipients(self.identities(room), me: keyRing.identity))
            try? await Task.sleep(for: GroupCallKeyRing.switchDelay)
            guard self.ring === keyRing else { return }
            keyProvider.setKey(key: next.material, participantId: keyRing.identity, index: Int32(next.index))
            keyProvider.setCurrentKeyIndex(Int32(next.index))
        }
    }

    /// Ключ из ленты.
    private func receive(_ key: GroupCallKey) {
        guard let ring else {
            // Ключ звонка, в который я сейчас вхожу, может прийти раньше комнаты.
            if call?.id == key.callID {
                early.append(key)
                if early.count > Self.earlyLimit { early.removeFirst() }
            }
            return
        }
        guard ring.accept(key) else { return }
        apply(key)
        snapshot()
    }

    /// Ключ участника — в кольцо LiveKit.
    private func apply(_ key: GroupCallKey) {
        provider?.setKey(key: key.material, participantId: key.identity, index: Int32(key.index))
    }

    /// Разослать ключ участникам.
    private func send(_ key: GroupCallKey, to members: [String]) async {
        guard !members.isEmpty else { return }
        if !(await keys.send(key, to: members)) {
            AppLog.shared.note(.talk, "звонок группы: ключ \(key.index) не разослан (\(members.count))")
        }
    }

    /// identity участников комнаты (без меня).
    private func identities(_ room: Room) -> [String] { room.remoteParticipants.keys.map(\.stringValue) }

    /// Состояние участников и моих кнопок из комнаты.
    private func snapshot() {
        guard let room else { return }
        participants = room.remoteParticipants.values.compactMap { p -> Participant? in
            guard let id = p.identity?.stringValue else { return nil }
            return Participant(identity: id, memberID: groupCallMember(id), speaking: p.isSpeaking, micOn: p.isMicrophoneEnabled(),
                               cameraOn: p.isCameraEnabled(), secured: ring?.has(id) ?? false)
        }.sorted { $0.identity < $1.identity }
        micOn = room.localParticipant.isMicrophoneEnabled()
        cameraOn = room.localParticipant.isCameraEnabled()
    }
}
