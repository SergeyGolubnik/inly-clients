//
//  GroupCallRinger.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: групповой звонок через CallKit (C-0071): VoIP-пуш → системный входящий «<группа>»; «Ответить» → вход в
//  комнату, «Отклонить» → отказ серверу; звон гаснет через 45 с, с концом звонка, при входе или отказе на другом моём
//  устройстве; пропущенный — строка журнала. Исходящий и вход по баннеру — тоже системный звонок (звук звонка включает
//  CallKit). Без CallKit (симулятор, флаг выключен) — менеджер напрямую, LiveKit сам ведёт аудиосессию.
//  Зачем: iOS завершает приложение, если VoIP-пуш не закончился звонком в CallKit; звонок группы на заблокированном
//  iPhone и при выгруженном приложении — как 1:1 (ADR-078 п. 5).
//  Связи: GroupCallManager, CallKitBridge (+groupDelegate), VoIPPushService (`onGroupIncoming`), GroupCallsBackend
//  (опрос, не кончился ли звонок, пока звонит).
//

import Foundation

/// Звон и системный звонок для групповых звонков.
@MainActor
final class GroupCallRinger: GroupCallSystemDelegate {
    /// Сколько звонит входящий (`GROUP_CALL_RING_S`).
    static let ringTime: Duration = .seconds(45)
    /// Как часто спрашивать сервер, идёт ли ещё звонок, пока звонит (сокет после пробуждения пушем может молчать).
    static let pollEvery: Duration = .seconds(3)

    /// Менеджер звонков.
    let manager: GroupCallManager
    /// Сервер (опрос идущего звонка).
    private let backend: GroupCallsBackend
    /// Мост CallKit; nil — системного звонка нет.
    private let callKit: () -> (any GroupCallSystemUI)?
    /// Имя группы для системного экрана; nil — неизвестно.
    var groupTitle: (String) -> String? = { _ in nil }
    /// Строка журнала «пропущенный».
    var onJournal: ((RecentCall) -> Void)?
    /// Часы.
    private let now: () -> Date

    /// Звонящие входящие: UUID → пуш и когда пришёл.
    private var ringing: [UUID: (push: GroupCallIncomingPush, at: Date)] = [:]
    /// Ожидание конца звона по UUID.
    private var watches: [UUID: Task<Void, Never>] = [:]
    /// UUID системного звонка, в котором я сейчас (входящий = id звонка, исходящий — новый).
    private var current: UUID?

    /// Звон с менеджером, сервером и мостом CallKit.
    init(manager: GroupCallManager, backend: GroupCallsBackend, callKit: @escaping () -> (any GroupCallSystemUI)?,
         now: @escaping () -> Date = Date.init) {
        self.manager = manager
        self.backend = backend
        self.callKit = callKit
        self.now = now
        manager.onRingStop = { [weak self] callID, reason in self?.stopRing(callID: callID, reason: reason) }
        manager.onLeft = { [weak self] _ in self?.systemLeft() }
    }

    // MARK: - Входящий

    /// VoIP-пуш группового звонка: сообщить CallKit сразу; `completion` — завершение обработки пуша PushKit.
    func incoming(_ push: GroupCallIncomingPush, completion: @escaping () -> Void) {
        guard let bridge = callKit() else { return completion() }
        let id = push.uuid
        let name = groupTitle(push.groupID) ?? L10n.Call.incomingUnknownName
        bridge.markGroup(id)
        if manager.busy || ringing[id] != nil {
            // Уже в звонке или этот звон уже идёт: системе нужен звонок — показать и сразу закончить.
            bridge.reportIncoming(id: id, name: name, handle: GroupChat.key(push.groupID)) { _ in
                if self.ringing[id] == nil { bridge.reportEnded(id: id, reason: .busy) }
                completion()
            }
            return
        }
        ringing[id] = (push, now())
        AppLog.shared.note(.talk, "звонок группы: входящий \(push.callID.prefix(8)) (CallKit)")
        bridge.reportIncoming(id: id, name: name, handle: GroupChat.key(push.groupID)) { [weak self] error in
            if error != nil {
                // Не беспокоить, идёт другой звонок — тихо: звонок группы идёт дальше, баннер в чате остаётся.
                self?.drop(id)
            }
            completion()
        }
        if push.video { bridge.reportVideo(id: id, hasVideo: true) }
        watch(id, push: push)
    }

    /// Пока звонит: 45 с или звонок кончился на сервере — пропущенный.
    private func watch(_ id: UUID, push: GroupCallIncomingPush) {
        watches[id]?.cancel()
        watches[id] = Task { @MainActor [weak self, backend] in
            let deadline = ContinuousClock.now + Self.ringTime
            while ContinuousClock.now < deadline {
                try? await Task.sleep(for: Self.pollEvery)
                guard !Task.isCancelled, self?.ringing[id] != nil else { return }
                // Звонок группы ещё тот же (ошибка сети — спросить в следующий раз).
                let state: GroupCallInfo?
                do {
                    state = try await backend.active(groupID: push.groupID)
                } catch let error as GroupCallError where error.code == "group_not_found" || error.code == "group_forbidden" {
                    // При обрыве сокета сам опрос может первым обнаружить отзыв доступа.
                    guard !Task.isCancelled, self?.ringing[id] != nil else { return }
                    self?.manager.onAnsweredElsewhere(callID: push.callID)
                    self?.manager.onEnded(groupID: push.groupID, callID: push.callID)
                    return
                } catch { continue }
                guard !Task.isCancelled, self?.ringing[id] != nil else { return }
                guard let state, state.id == push.callID, !state.ended else {
                    self?.manager.onEnded(groupID: push.groupID, callID: push.callID)
                    return
                }
                // После пробуждения от пуша кадр сокета мог не прийти до окончания звона.
                self?.manager.onCall(state)
            }
            guard !Task.isCancelled else { return }
            self?.stopRing(callID: push.callID, reason: .ringTimeout)
        }
    }

    /// Погасить звон: системе — конец, в журнал — пропущенный (кроме ответа на другом устройстве и своего отказа).
    func stopRing(callID: String, reason: CallEndReason) {
        guard let id = UUID(uuidString: callID), let entry = ringing[id] else { return }
        drop(id)
        callKit()?.reportEnded(id: id, reason: reason)
        guard reason != .answeredElsewhere, reason != .declined else { return }
        AppLog.shared.note(.talk, "звонок группы: пропущенный \(callID.prefix(8))")
        onJournal?(RecentCall(id: callID, outgoing: false, viaLink: false, contactID: GroupChat.key(entry.push.groupID),
                              createdAt: entry.at, answeredAt: nil, endedAt: now(), endReason: .ringTimeout))
    }

    /// Забыть звон.
    private func drop(_ id: UUID) {
        ringing[id] = nil
        watches[id]?.cancel()
        watches[id] = nil
    }

    // MARK: - Из приложения

    /// Начать звонок в группе (кнопка в шапке): системный звонок, затем комната.
    func start(groupID: String, video: Bool) async -> Bool {
        guard let bridge = callKit() else { return await manager.start(groupID: groupID, video: video) }
        let id = UUID()
        return await systemCall(bridge, id: id, groupID: groupID, video: video) { [manager] in
            await manager.start(groupID: groupID, video: video, systemAudio: true)
        }
    }

    /// Войти в идущий звонок (баннер «Войти»): системный звонок, затем комната.
    func join(callID: String, groupID: String, video: Bool) async -> Bool {
        guard let bridge = callKit() else { return await manager.join(callID: callID, video: video) }
        if let id = UUID(uuidString: callID), ringing[id] != nil {
            // Звон и его таймер снимает groupAnswer, когда CallKit примет запрос.
            guard !manager.busy else { return false }
            do {
                try await bridge.requestGroupAnswer(id: id)
                return true
            } catch {
                return false
            }
        }
        // После тайм-аута входящий UUID уже завершён в CallKit. У комнаты остаётся исходный callID.
        return await systemCall(bridge, id: UUID(), groupID: groupID, video: video) { [manager] in
            await manager.join(callID: callID, video: video, systemAudio: true)
        }
    }

    /// Исходящий системный звонок вокруг входа в комнату.
    private func systemCall(_ bridge: any GroupCallSystemUI, id: UUID, groupID: String, video: Bool, enter: () async -> Bool) async -> Bool {
        guard !manager.busy else { return false }
        bridge.markGroup(id)
        do {
            try await bridge.startOutgoing(id: id, name: groupTitle(groupID) ?? L10n.Call.incomingUnknownName, handle: GroupChat.key(groupID))
        } catch {
            return false
        }
        if video { bridge.reportVideo(id: id, hasVideo: true) }
        current = id
        guard await enter() else {
            if current == id {
                current = nil
                bridge.reportEnded(id: id, reason: .error)
            }
            return false
        }
        bridge.reportConnected(id: id)
        return true
    }

    /// Менеджер закончил звонок (выход, конец, обрыв): системе — «Завершить».
    private func systemLeft() {
        guard let id = current else { return }
        current = nil
        callKit()?.requestEnd(id: id)
    }

    // MARK: - GroupCallSystemDelegate

    /// «Ответить» на системном экране: вход в комнату.
    func groupAnswer(id: UUID) async -> Bool {
        guard let entry = ringing[id] else { return false }
        drop(id)
        current = id
        let ok = await manager.join(callID: entry.push.callID, video: entry.push.video, systemAudio: true)
        if !ok, current == id { current = nil }
        return ok
    }

    /// «Завершить» / «Отклонить»: звонит — отказ, в звонке — выход.
    func groupEnd(id: UUID) {
        if let entry = ringing[id] {
            drop(id)
            Task { await manager.decline(callID: entry.push.callID) }
            return
        }
        guard current == id else { return }
        current = nil
        Task { await manager.leave() }
    }

    /// Микрофон на системном экране.
    func groupMute(id: UUID, muted: Bool) {
        guard current == id else { return }
        manager.setMicrophone(!muted)
    }

    /// Звук звонка включён системой.
    func groupAudioActivated() { manager.audioActivated() }

    /// Звук звонка выключен системой.
    func groupAudioDeactivated() { manager.audioDeactivated() }

    /// Демон CallKit сбросил звонки: звон забыт, из звонка — выход.
    func groupReset() {
        for id in Array(ringing.keys) { drop(id) }
        guard current != nil else { return }
        current = nil
        Task { await manager.leave() }
    }
}
