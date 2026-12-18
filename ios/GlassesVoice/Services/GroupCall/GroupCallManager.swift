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
        /// Полная identity участника комнаты LiveKit.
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
    /// Проверка передачи не зависит от получения событий LiveKit и веб-сокета Inly.
    @ObservationIgnored private var lease: GroupCallMediaLease?
    /// Ключи кадров для LiveKit.
    private var provider: BaseKeyProvider?
    /// События комнаты.
    private var events: GroupCallRoomEvents?
    /// Попытка входа владеет комнатой до выхода. Старая задача не должна закрыть следующую комнату.
    @ObservationIgnored private var entryID: UUID?
    /// Пока HTTP в пути, id комнаты может быть ещё неизвестен. Запоминаем концы только до ответа.
    @ObservationIgnored private var endedDuringRequest: [UUID: Set<String>] = [:]
    /// Кадр со свежим составом может обогнать билет входа.
    @ObservationIgnored private var updatesDuringEntry: [String: GroupCallInfo] = [:]
    /// Свежий кадр или новый запрос отменяет применение запоздалого состава из HTTP.
    @ObservationIgnored private var refreshRequests: [String: UUID] = [:]
    /// Ключи, пришедшие до входа в комнату (новичок узнаёт их раньше, чем LiveKit подключился).
    private var early: [GroupCallKey] = []
    /// С какого момента я в комнате (для журнала).
    private var liveSince: Date?
    /// Системная попытка до выхода из комнаты. Без CallKit сессию ведёт LiveKit.
    @ObservationIgnored private var systemAudio: GroupCallSystemAudio?

    /// Менеджер с сервером и каналом ключей.
    init(backend: GroupCallsBackend, keys: GroupCallKeyChannel, now: @escaping () -> Date = Date.init) {
        self.backend = backend
        self.keys = keys
        self.now = now
        keys.onKey = { [weak self] key in self?.receive(key) }
    }

    // MARK: - Вход и выход

    /// Начать звонок в группе или войти в идущий; `systemAudio` — звук ведёт CallKit.
    func start(groupID: String, video: Bool, systemAudio: GroupCallSystemAudio? = nil) async -> Bool {
        await enter(video: video, systemAudio: systemAudio) { [backend] in
            try await backend.start(groupID: groupID, clientID: UUID().uuidString.lowercased(), video: video)
        }
    }

    /// Войти в звонок (баннер, ответ на звон).
    func join(callID: String, video: Bool, systemAudio: GroupCallSystemAudio? = nil) async -> Bool {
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
        systemAudio?.microphoneRequested = on
        guard let room, phase == .live, !on || systemAudio?.active != false else { return }
        Task { @MainActor [weak self] in
            guard let self, self.room === room else { return }
            if let audio = self.systemAudio {
                guard !audio.ended, audio.microphoneRequested == on, !on || audio.active else { return }
            }
            guard !on || self.lease?.valid == true else { return }
            do {
                _ = try await room.localParticipant.setMicrophone(enabled: on)
            } catch {
                AppLog.shared.note(.talk, "звонок группы: микрофон не переключился (\(error.localizedDescription))")
            }
            self.snapshot()
        }
    }

    /// Камера.
    func setCamera(_ on: Bool) {
        guard let room else { return }
        Task { @MainActor [weak self] in
            guard self?.room === room, !on || self?.lease?.valid == true else { return }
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
        if let systemAudio {
            guard systemAudio.active else { return }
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

    /// Комната уже допущена. CallKit может включать и выключать звук много раз.
    private func updateSystemAudio(_ active: Bool) {
        guard let audio = systemAudio, let room else { return }
        if active {
            guard phase == .live, lease?.valid == true else { return }
        }
        do {
            try AudioManager.shared.setEngineAvailability(active ? .default : .none)
        } catch {
            AppLog.shared.note(.audio, "звонок группы: ошибка движка звука (\(error.localizedDescription))")
            return
        }
        guard active else { return }
        if speakerOn { try? AVAudioSession.sharedInstance().overrideOutputAudioPort(.speaker) }
        if audio.microphoneRequested, !room.localParticipant.isMicrophoneEnabled() { setMicrophone(true) }
    }

    // MARK: - Кадры и баннер

    /// Доступ к группе изменился. Поздний ответ от прежнего членства не должен вернуть плашку.
    func invalidateBanner(groupID: String) {
        refreshRequests[groupID] = nil
        // Состоянием моей комнаты управляет сверка допуска, а не каталог чатов.
        if !busy || call?.groupID != groupID { active[groupID] = nil }
    }

    /// Звонок группы при открытии чата и переподключении (`GET …/calls/active`).
    func refreshActive(groupID: String) async {
        let previous = active[groupID]
        let previousEntry = entryID
        let requestID = UUID()
        refreshRequests[groupID] = requestID
        endedDuringRequest[requestID] = []
        defer {
            endedDuringRequest[requestID] = nil
            if refreshRequests[groupID] == requestID { refreshRequests[groupID] = nil }
        }
        let latest: GroupCallInfo?
        do {
            latest = try await backend.active(groupID: groupID)
        } catch let error as GroupCallError where error.deniesAccess {
            latest = nil
        } catch {
            // Ошибка сети не означает, что комнату закрыли.
            return
        }
        // За время запроса мог прийти более свежий кадр сокета.
        guard refreshRequests[groupID] == requestID, active[groupID] == previous else { return }
        if call?.groupID == groupID, previousEntry != entryID { return }
        if let latest, endedDuringRequest[requestID]?.contains(latest.id) == true { return }
        if let previous, call?.id == previous.id, busy, latest?.id != previous.id || latest?.ended == true {
            onEnded(groupID: groupID, callID: previous.id)
        }
        if let latest, !latest.ended {
            active[groupID] = latest
            updateParticipants(latest)
        } else {
            active[groupID] = nil
        }
    }

    /// Кадр `group_call`: звонок начался или сменился состав.
    func onCall(_ info: GroupCallInfo) {
        if info.ended { return onEnded(groupID: info.groupID, callID: info.id) }
        refreshRequests[info.groupID] = nil
        active[info.groupID] = info
        if phase == .connecting, call == nil { updatesDuringEntry[info.id] = info }
        updateParticipants(info)
    }

    /// Событие сразу сужает допуск. Поздний кадр не возвращает ушедшему доступ к новому ключу.
    private func updateParticipants(_ info: GroupCallInfo) {
        guard let ring, ring.callID == info.id, ring.groupID == info.groupID else { return }
        if phase == .live || lease?.valid == true, !info.identities.contains(ring.identity) {
            return onEnded(groupID: info.groupID, callID: info.id)
        }
        lease?.invalidateRequest()
        call = info
        distribute(ring.serverMembers(info.identities, refreshed: false))
    }

    /// Кадр `group_call_ended` (или пуш): звонок закончился.
    func onEnded(groupID: String, callID: String) {
        for requestID in endedDuringRequest.keys { endedDuringRequest[requestID]?.insert(callID) }
        if active[groupID]?.id == callID { active[groupID] = nil }
        onRingStop?(callID, .ringTimeout)
        guard call?.id == callID, call?.groupID == groupID else { return }
        if busy { close(.ended, error: Self.endedError) }
        else if error == Self.connectError { error = Self.endedError }
    }

    /// Кадр `call_answered_elsewhere` с id группового звонка: звон здесь гасится.
    func onAnsweredElsewhere(callID: String) {
        onRingStop?(callID, .answeredElsewhere)
    }

    // MARK: - Комната

    /// Вход: билет сервера, затем комната; false — не вышло (`error` — почему).
    private func enter(video: Bool, systemAudio: GroupCallSystemAudio?, _ request: () async throws -> GroupCallJoin) async -> Bool {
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
        updatesDuringEntry = [:]
        let attempt = UUID()
        entryID = attempt
        endedDuringRequest[attempt] = []
        defer { endedDuringRequest[attempt] = nil }
        let join: GroupCallJoin
        do {
            join = try await request()
        } catch {
            guard entryID == attempt else { return false }
            entryID = nil
            updatesDuringEntry = [:]
            self.error = (error as? GroupCallError)?.code ?? GroupCallError.network.code
            phase = .ended
            AppLog.shared.note(.talk, "звонок группы: сервер не пустил (\(self.error ?? "?"))")
            return false
        }
        guard entryID == attempt else { return false }
        guard !join.call.ended, endedDuringRequest[attempt]?.contains(join.call.id) != true else {
            close(.ended, error: Self.endedError)
            return false
        }
        let current = updatesDuringEntry[join.call.id] ?? join.call
        updatesDuringEntry = [:]
        active[current.groupID] = current
        call = current
        identity = join.identity
        if await connect(join, video: video, systemAudio: systemAudio) { return true }
        guard entryID == attempt else { return false }
        _ = close(.ended, error: Self.connectError)
        await backend.leave(callID: join.call.id)
        return false
    }

    /// Подключение к комнате LiveKit; false — не вышло (закрывает вызывающий).
    private func connect(_ join: GroupCallJoin, video: Bool, systemAudio: GroupCallSystemAudio?) async -> Bool {
        let keyRing = GroupCallKeyRing(groupID: join.call.groupID, callID: join.call.id, identity: join.identity)
        ring = keyRing
        // Ключ по участнику: режим — только конструктором; материал — base64 из `k` (как Android).
        let keyProvider = BaseKeyProvider(isSharedKey: false)
        provider = keyProvider
        guard install(keyRing.mine, on: keyProvider) else { return false }
        for key in early where keyRing.accept(key) { apply(key) }
        early = []
        guard configureAudio(systemAudio: systemAudio, video: video) else { return false }
        let observer = GroupCallRoomEvents { [weak self, weak keyRing] event in
            // События старого делегата могли уже уйти в очередь до disconnect.
            guard let self, let keyRing, self.ring === keyRing else { return }
            self.onRoom(event)
        }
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
        guard room === created else {
            // Если connect завершился после отмены, убедиться, что старое подключение закрыто.
            await created.disconnect()
            return false
        }
        // Во время connect могли отозвать вход. Билет и события сами по себе не разрешают публикацию.
        let check = mediaLease(for: keyRing)
        lease = check
        guard await check.start(), check.valid, room === created, systemAudio?.ended != true else { return false }
        phase = .live
        liveSince = now()
        snapshot()
        AppLog.shared.note(.talk, "звонок группы: в комнате, участников \(created.remoteParticipants.count)")
        distribute(keyRing.joined(identities(created)))
        // Не ждём didActivate внутри ответа: CallKit может прислать его только после fulfill.
        if let systemAudio {
            systemAudio.ready { [weak self] active in self?.updateSystemAudio(active) }
        } else {
            setMicrophone(true)
        }
        if video { setCamera(true) }
        return true
    }

    /// По свежему снимку меняем ключи сразу, независимо от занятости канала рассылки.
    private func mediaLease(for keyRing: GroupCallKeyRing) -> GroupCallMediaLease {
        GroupCallMediaLease(backend: backend, groupID: keyRing.groupID, callID: keyRing.callID, identity: keyRing.identity) {
            [weak self] info in
            guard let self, self.ring === keyRing else { return }
            self.refreshRequests[info.groupID] = nil
            if self.active[info.groupID] != info { self.active[info.groupID] = info }
            if self.call != info { self.call = info }
            self.distribute(keyRing.serverMembers(info.identities, refreshed: true))
        } onLoss: { [weak self] revoked in
            guard let self, self.ring === keyRing else { return }
            if !revoked { AppLog.shared.note(.talk, "звонок группы: истёк срок проверки состава") }
            // Задержавшийся REST leave может закрыть следующий вход в тот же звонок.
            self.onEnded(groupID: keyRing.groupID, callID: keyRing.callID)
        }
    }

    /// Аудиосессия: под CallKit — вручную (движок звука ждёт `didActivate`), иначе — LiveKit сам.
    private func configureAudio(systemAudio: GroupCallSystemAudio?, video: Bool) -> Bool {
        guard systemAudio?.ended != true else { return false }
        self.systemAudio = systemAudio
        speakerOn = video
        AudioManager.shared.audioSession.isAutomaticConfigurationEnabled = systemAudio == nil
        AudioManager.shared.isSpeakerOutputPreferred = video
        do {
            try AudioManager.shared.setEngineAvailability(systemAudio == nil ? .default : .none)
            return true
        } catch {
            AppLog.shared.note(.audio, "звонок группы: не удалось подготовить звук (\(error.localizedDescription))")
            return false
        }
    }

    /// Закрывает комнату; возвращает id звонка, если он был.
    @discardableResult
    private func close(_ next: Phase, error: String?) -> String? {
        let callID = ring?.callID ?? call?.id
        entryID = nil
        lease?.stop()
        lease = nil
        systemAudio?.end()
        systemAudio = nil
        if let room {
            // disconnect сначала посылает leave через сигналинг. До него закрываем старый ключ
            // неразосланным случайным и независимо останавливаем захват каждой дорожки.
            if let ring, let provider { _ = install(ring.rotate(), on: provider) }
            for publication in room.localParticipant.localAudioTracks + room.localParticipant.localVideoTracks {
                if let track = publication.track { Task { try? await track.stop() } }
            }
            Task { await room.disconnect() }
        }
        noteJournal()
        room = nil
        events = nil
        provider = nil
        ring = nil
        early = []
        updatesDuringEntry = [:]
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
            guard phase == .live, let room, identities(room).contains(who) else { return }
            distribute(ring?.joined([who]))
        case .left(let who):
            // HTTP, начатый до выхода, не подтверждает следующий вход с тем же member_id.
            if let ring { refreshRequests[ring.groupID] = nil }
            lease?.invalidateRequest()
            distribute(ring?.left(who))
        case .revoked:
            if let call { onEnded(groupID: call.groupID, callID: call.id) }
            return
        case .lost:
            guard room != nil, let callID = close(.ended, error: Self.connectError) else { return }
            Task { await backend.leave(callID: callID) }
            return
        case .changed:
            break
        }
        snapshot()
    }

    /// Ключ и индекс проверяем до публикации и до рассылки. SDK обновляет также уже идущие дорожки.
    private func install(_ key: GroupCallKey, on provider: BaseKeyProvider) -> Bool {
        let index = Int32(key.index)
        provider.setKey(key: key.material, participantId: key.identity, index: index)
        provider.setCurrentKeyIndex(index)
        return provider.getCurrentKeyIndex() == index && provider.exportKey(participantId: key.identity, index: index) == Data(key.material.utf8)
    }

    /// Новичку — текущий ключ. При выходе переключаем индекс до первой приостановки задачи.
    private func distribute(_ change: GroupCallKeyRing.Distribution?) {
        guard let change, let keyRing = ring else { return }
        if change.rotated {
            guard let provider, install(change.key, on: provider) else {
                return onEnded(groupID: keyRing.groupID, callID: keyRing.callID)
            }
        }
        guard !change.members.isEmpty else { return }
        Task { @MainActor [weak self] in
            guard let self, self.ring === keyRing, self.lease?.valid == true else { return }
            await self.send(change)
        }
    }

    /// Ключ из ленты.
    private func receive(_ key: GroupCallKey) {
        guard let ring else {
            // Ключ звонка, в который я сейчас вхожу, может прийти раньше комнаты.
            if phase == .connecting, call?.id == key.callID, call?.groupID == key.groupID {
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
    private func send(_ change: GroupCallKeyRing.Distribution) async {
        guard !change.members.isEmpty, let ring, ring.mine == change.key else { return }
        if await keys.send(change) {
            ring.sent(change)
        } else {
            AppLog.shared.note(.talk, "звонок группы: ключ \(change.key.index) не разослан (\(change.members.count))")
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
