//
//  CallKitBridge.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: системный звонок через CallKit — `CXProvider` (входящий на заблокированном iPhone, в машине, на часах;
//  удержание при сотовом; аудиосессия звонка) и `CXCallController` (исходящий, «Завершить» и «Звук выкл.» из
//  приложения); id звонка в системе = id звонка на сервере (входящий) или новый UUID (исходящий).
//  Зачем: план «Общение», фаза 5 (§4.3, §7): Сова↔Сова как обычный звонок; `includesCallsInRecents = false` в 2.0-A
//  (без обработчика «Недавних» касание там ничего не делало бы), одна группа, без видео; звук звонка включает система
//  (`didActivate`), пайплайн при этом не трогает `setActive`.
//  Связи: CallSystemUI (протокол для CallEngine), CallKitBridge+Provider (делегат CXProvider), CallEngine, VoIPPushService.
//

import AVFoundation
import CallKit
import UIKit

/// Мост к CallKit.
@MainActor
final class CallKitBridge: NSObject, GroupCallSystemUI {
    /// Получатель действий системы (движок звонков).
    weak var delegate: (any CallSystemUIDelegate)?
    /// Получатель действий по групповым звонкам (C-0071): их UUID — в `groupCalls`.
    weak var groupDelegate: (any GroupCallSystemDelegate)?
    /// Групповые звонки среди `calls` (UUID = id звонка на сервере).
    private(set) var groupCalls: Set<UUID> = []
    /// Аудиосессия сейчас включена для группового звонка (выключение — тому же получателю).
    var groupAudio = false

    /// Провайдер звонков приложения.
    let provider: CXProvider
    /// Запросы действий пользователя к системе.
    private let controller = CXCallController()
    /// Звонки, о которых знает система.
    private(set) var calls: Set<UUID> = []
    /// Звонки, которые завершаются действием «Завершить» (их конец системе уже известен).
    var ending: Set<UUID> = []
    /// Журнал.
    let log = AppLog.shared

    /// Мост с провайдером; делегат провайдера — на главной очереди.
    override init() {
        provider = CXProvider(configuration: Self.configuration())
        super.init()
        provider.setDelegate(self, queue: nil)
    }

    /// Настройки провайдера: видео — в сборке с WebRTC (план 2026-10-17-video-calls), одна группа из одного звонка, без
    /// «Недавних», значок — знак Inly.
    static func configuration() -> CXProviderConfiguration {
        // Настройки.
        let configuration = CXProviderConfiguration()
        #if VIDEO_CALLS
        configuration.supportsVideo = true
        #else
        configuration.supportsVideo = false
        #endif
        configuration.maximumCallGroups = 1
        configuration.maximumCallsPerCallGroup = 1
        configuration.supportedHandleTypes = [.generic]
        // Звонки контактам видны в «Недавних» и перезваниваются оттуда через INStartCallIntent (C-0018, ADR-042).
        configuration.includesCallsInRecents = true
        configuration.iconTemplateImageData = iconTemplate()
        return configuration
    }

    /// Значок на системном экране звонка: знак Inly растром (CallKit берёт только прозрачность), 120 × 120 px.
    private static func iconTemplate() -> Data? {
        // Квадрат значка: 40 pt × 3 = 120 px.
        InlyMark.image(side: 40)?.pngData()
    }

    // MARK: - CallSystemUI

    /// Исходящий: `CXStartCallAction` с именем собеседника на системном экране.
    func startOutgoing(id: UUID, name: String, handle contactID: String?) async throws {
        // Собеседник для системы: id контакта Inly (перезвон из «Недавних», C-0018), без него — имя.
        let handle = CXHandle(type: .generic, value: contactID ?? name)
        calls.insert(id)
        do {
            try await controller.request(CXTransaction(action: CXStartCallAction(call: id, handle: handle)))
        } catch {
            forget(id)
            log.note(.talk, "звонок: CallKit не начал исходящий — \(error.localizedDescription)")
            throw error
        }
        provider.reportCall(with: id, updated: update(name: name, handle: contactID))
    }

    /// Входящий: `reportNewIncomingCall` сразу (до возврата из обработчика VoIP-пуша).
    func reportIncoming(id: UUID, name: String, handle contactID: String?, completion: @escaping (Error?) -> Void) {
        calls.insert(id)
        provider.reportNewIncomingCall(with: id, update: update(name: name, handle: contactID)) { [weak self] error in
            Task { @MainActor [weak self] in
                if let error {
                    self?.forget(id)
                    self?.log.note(.talk, "звонок: CallKit не показал входящий — \(error.localizedDescription)")
                }
                completion(error)
            }
        }
    }

    /// Исходящий соединяется.
    func reportConnecting(id: UUID) {
        guard calls.contains(id) else { return }
        provider.reportOutgoingCall(with: id, startedConnectingAt: nil)
    }

    /// Разговор начался (исходящий; у входящего это делает ответ).
    func reportConnected(id: UUID) {
        guard calls.contains(id) else { return }
        provider.reportOutgoingCall(with: id, connectedAt: nil)
    }

    /// «Завершить» в приложении: `CXEndCallAction` (система закрывает свой экран и выключает звук).
    func requestEnd(id: UUID) {
        guard calls.contains(id), !ending.contains(id) else { return }
        ending.insert(id)
        controller.request(CXTransaction(action: CXEndCallAction(call: id))) { [weak self] error in
            guard let error else { return }
            Task { @MainActor [weak self] in
                // Система не приняла действие — сообщить конец напрямую.
                self?.log.note(.talk, "звонок: CallKit не принял «Завершить» — \(error.localizedDescription)")
                self?.provider.reportCall(with: id, endedAt: nil, reason: .remoteEnded)
                self?.forget(id)
            }
        }
    }

    /// «Звук выкл.» в приложении — то же на системном экране.
    func requestMute(id: UUID, muted: Bool) {
        guard calls.contains(id) else { return }
        controller.request(CXTransaction(action: CXSetMutedCallAction(call: id, muted: muted))) { _ in }
    }

    /// «Продолжить» в приложении после удержания: `CXSetHeldCallAction` — система отпускает звук звонку (didActivate).
    func requestHold(id: UUID, onHold: Bool) {
        guard calls.contains(id) else { return }
        controller.request(CXTransaction(action: CXSetHeldCallAction(call: id, onHold: onHold))) { [weak self] error in
            guard let error else { return }
            Task { @MainActor [weak self] in
                self?.log.note(.talk, "звонок: CallKit не снял удержание — \(error.localizedDescription)")
            }
        }
    }

    /// Видео в звонке: системный экран, гарнитура и машина показывают видеозвонок.
    func reportVideo(id: UUID, hasVideo: Bool) {
        guard calls.contains(id) else { return }
        // Только поле видео.
        let update = CXCallUpdate()
        update.hasVideo = hasVideo
        provider.reportCall(with: id, updated: update)
    }

    /// Конец не по действию системы: собеседник, сервер, сеть.
    func reportEnded(id: UUID, reason: CallEndReason) {
        guard calls.contains(id), !ending.contains(id) else { return }
        provider.reportCall(with: id, endedAt: nil, reason: Self.endedReason(reason))
        forget(id)
    }

    // MARK: - Помощники

    /// Забывает звонок.
    func forget(_ id: UUID) {
        calls.remove(id)
        ending.remove(id)
        groupCalls.remove(id)
    }

    /// Звонок `id` — групповой: действия системы по нему уходят `groupDelegate`.
    func markGroup(_ id: UUID) {
        groupCalls.insert(id)
    }

    /// Вход из плашки во время звона идёт тем же путём, что и «Ответить» на системном экране.
    func requestGroupAnswer(id: UUID) async throws {
        try await controller.request(CXTransaction(action: CXAnswerCallAction(call: id)))
    }

    /// Описание звонка для системы: имя, без видео, удержание можно (входящий сотовый), без DTMF и групп.
    private func update(name: String, handle contactID: String?) -> CXCallUpdate {
        // Описание.
        let update = CXCallUpdate()
        update.remoteHandle = CXHandle(type: .generic, value: contactID ?? name)
        update.localizedCallerName = name
        update.hasVideo = false
        update.supportsHolding = true
        update.supportsGrouping = false
        update.supportsUngrouping = false
        update.supportsDTMF = false
        return update
    }

    /// Причина конца для системы (пропущенный — «не ответили», отказ — «не удалось»).
    static func endedReason(_ reason: CallEndReason) -> CXCallEndedReason {
        switch reason {
        case .ringTimeout, .waitTimeout: return .unanswered
        case .answeredElsewhere: return .answeredElsewhere
        case .hangupCaller, .hangupCallee, .declined, .cancelled, .maxDuration, .balanceEmpty, .freeLimit, .trafficLimit: return .remoteEnded
        default: return .failed
        }
    }

    /// Аудиосессия под звонок до её включения системой: `.playAndRecord` + `.voiceChat`, Bluetooth HFP (как пайплайн
    /// в режиме `.call` — режим потом не меняется).
    func prepareAudioSession() {
        // Общая сессия.
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playAndRecord, mode: .voiceChat, options: [.allowBluetoothHFP])
        } catch {
            log.note(.audio, "звонок: категория сессии под CallKit не выставлена — \(error.localizedDescription)")
        }
    }
}
