//
//  CallDeviceChecks.swift
//  Inly · Настройки · Разработчик (только DEBUG)
//
//  Что делает: проверки звонков на iPhone без касаний по аргументам запуска — ответ на входящий с автоответом
//  (`-callAutoAnswer N`, запоминается на 2 ч и срабатывает, когда приложение разбудит VoIP-пуш; потом выключается
//  сам — ERR-0259), звонок по ссылке для гостя в Chrome
//  (`-callLinkTest N`; ссылка — в журнал), приглашение пробника (`-inviteRedeem КОД`); видео (план 2026-10-17-video-calls):
//  ответ на ссылку по коду (`-callLinkAnswer КОД`), камера с начала (`-callVideo`), сразу реле (`-videoForceRelay`);
//  групповой звонок без экранов (`-groupCallProbe <group_id|new>`, C-0071).
//  Зачем: владелец 12.10 — «сначала на телефоне», фаза 5 проверяется полностью перед закрытием; итог читается в журнале
//  (`devicectl … copy from … Documents/journal.log`), второй iPhone заменяет `Scripts/call-contact-probe.mjs`.
//  Связи: AppContainer (`launch`), CallEngine, CallKitBridge, VoIPPushService, CommunicationService, LaunchArgument,
//  Docs/DeviceChecklist.md «Звонки».
//

#if DEBUG
import CallKit
import Foundation
import LiveKit

/// Проверки звонков на устройстве (DEBUG).
@MainActor
enum CallDeviceChecks {
    /// Ставит автоответ на VoIP-пуши и запускает проверки из аргументов запуска (до `voip.start()`).
    static func install(_ container: AppContainer) {
        // Звонки контейнера.
        let calls = container.calls
        if let value = LaunchArgument.callAutoAnswer.value {
            UserDefaults.standard.set(Int(value) ?? 0, forKey: StorageKeys.Defaults.debugCallAutoAnswer)
            UserDefaults.standard.set(Date().addingTimeInterval(autoAnswerLifetime).timeIntervalSince1970,
                                      forKey: StorageKeys.Defaults.debugCallAutoAnswerUntil)
        }
        container.voip.onIncoming = { [weak container] push, completion in
            guard let container else { return completion() }
            container.calls.receiveVoIP(push, completion: completion)
            autoAnswer(push, container: container)
        }
        #if VIDEO_CALLS
        // Петля видео с камерой рядом с ассистентом и переводчиком (спайк Ф12): через 1 с, 10 с, итог — в журнал.
        if LaunchArgument.videoProbe.isPresent {
            Task {
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                _ = await VideoLoopback().run(source: .camera, seconds: 10)
            }
        }
        #endif
        if let seconds = LaunchArgument.callLinkTest.value.flatMap(UInt64.init) { linkTest(calls, seconds: seconds) }
        if let code = LaunchArgument.inviteRedeem.value { redeem(code, container: container) }
        if let code = LaunchArgument.callLinkAnswer.value { linkAnswer(code, container: container) }
        if let group = LaunchArgument.groupCallProbe.value { groupCallProbe(group, container: container) }
    }

    /// Групповой звонок без экранов (C-0071 Ф5): вход, 20 с в комнате, выход; фазы и участники — в журнал.
    private static func groupCallProbe(_ value: String, container: AppContainer) {
        Task { [ringer = container.groupCalls, groups = container.messages.groups] in
            try? await Task.sleep(for: .seconds(3))
            var groupID = value.lowercased()
            if groupID == "new" {
                do { groupID = try await groups?.create(title: String("C0071 iOS probe"), contactIDs: []) ?? "" } catch {
                    return AppLog.shared.note(.error, "проверка: группа не создана — \(error.localizedDescription)")
                }
            }
            LiveKitSDK.setLogLevel(.debug)
            let manager = ringer.manager
            let ok = await ringer.start(groupID: groupID, video: false)
            AppLog.shared.note(.talk, "проверка: звонок группы \(groupID.prefix(8)) — \(ok ? "в комнате" : "нет (\(manager.error ?? "?"))")")
            guard ok else { return }
            // С запасом для позднего входа. Без аргумента — прежние 20 секунд.
            let duration = min(120, max(20, LaunchArgument.groupCallProbeSeconds.value.flatMap(Int.init) ?? 20))
            for second in stride(from: 5, through: duration, by: 5) {
                try? await Task.sleep(for: .seconds(5))
                AppLog.shared.note(.talk, "проверка: \(second) с, фаза \(manager.phase), микрофон \(manager.micOn), участников \(manager.participants.count)")
            }
            await manager.leave()
            AppLog.shared.note(.talk, "проверка: звонок группы — вышел, фаза \(manager.phase)")
        }
    }

    /// Ответ на ссылку-звонок по коду как приложение (`callee-by-link`); с `-callVideo` — камера после ответа.
    private static func linkAnswer(_ code: String, container: AppContainer) {
        Task { [calls = container.calls, communication = container.communication] in
            do {
                // Ссылка глазами этого устройства.
                let info = try await communication.link(code: code)
                guard let callID = info.callID else { return AppLog.shared.note(.error, "проверка: у ссылки \(code) нет звонка") }
                await calls.answer(callID: callID, role: .calleeByLink, peerName: info.fromLabel)
                AppLog.shared.note(.talk, "проверка: ответ на ссылку \(code)")
                guard LaunchArgument.callVideo.isPresent else { return }
                // Видео появляется с началом разговора — ждём его не дольше 10 с.
                for _ in 0..<50 where calls.video == nil { try? await Task.sleep(nanoseconds: 200_000_000) }
                calls.video?.setCamera(on: true)
            } catch {
                AppLog.shared.note(.error, "проверка: ответ на ссылку \(code) не вышел — \(error.localizedDescription)")
            }
        }
    }

    /// Звонок по ссылке: ссылка — в журнал (гость — `Scripts/call-page-chrome.mjs`), отбой через `seconds`.
    private static func linkTest(_ calls: CallEngine, seconds: UInt64) {
        // Звонок по ссылке: с камерой с начала при `-callVideo`.
        var request = CallRequest(target: .link(code: nil), label: String("Sova check"))
        request.video = LaunchArgument.callVideo.isPresent
        Task {
            await calls.call(request)
            if let link = calls.ticket?.link { AppLog.shared.note(.talk, "проверка: ссылка \(link.absoluteString)") }
            try? await Task.sleep(nanoseconds: seconds * 1_000_000_000)
            calls.hangUp()
        }
    }

    /// Принимает приглашение пробника и называет контакт.
    private static func redeem(_ code: String, container: AppContainer) {
        Task {
            do {
                let result = try await container.communication.redeem(code: code, via: .manualCode)
                container.communication.store.setLabel(String("Probe"), for: result.contact.id)
                AppLog.shared.note(.talk, "проверка: пробник в контактах (\(result.contact.id.prefix(8)))")
            } catch {
                AppLog.shared.note(.error, "проверка: приглашение \(code) не принято — \(error.localizedDescription)")
            }
        }
    }

    /// Сколько действует автоответ после запуска с `-callAutoAnswer` (с): забытый после пульта, он сбрасывал настоящие
    /// звонки владельца через N с (17.10, ERR-0259).
    private static let autoAnswerLifetime: TimeInterval = 2 * 3600

    /// Автоответ на входящий из VoIP-пуша: через 2 с — «Ответить» через CallKit, через N с разговора — отбой; срок
    /// вышел — выключается.
    private static func autoAnswer(_ push: CallIncomingPush?, container: AppContainer) {
        // Настройки устройства.
        let defaults = UserDefaults.standard
        // Секунд разговора до отбоя (0 — автоответ выключен).
        let seconds = defaults.integer(forKey: StorageKeys.Defaults.debugCallAutoAnswer)
        guard seconds > 0 else { return }
        guard Date().timeIntervalSince1970 < defaults.double(forKey: StorageKeys.Defaults.debugCallAutoAnswerUntil) else {
            defaults.set(0, forKey: StorageKeys.Defaults.debugCallAutoAnswer)
            AppLog.shared.note(.talk, "проверка: срок автоответа вышел — выключен, звонок ждёт человека")
            return
        }
        guard let push, let callKit = container.callKit else { return }
        Task {
            try? await Task.sleep(nanoseconds: 2_000_000_000)
            AppLog.shared.note(.talk, "проверка: автоответ на \(push.callID.prefix(8))")
            callKit.requestAnswer(id: push.uuid)
            try? await Task.sleep(nanoseconds: UInt64(seconds) * 1_000_000_000)
            container.calls.hangUp()
        }
    }
}

/// Ответ из приложения через CallKit (DEBUG-автоответ): система ведёт его как нажатие «Ответить».
extension CallKitBridge {
    /// «Ответить» на входящий `id`.
    func requestAnswer(id: UUID) {
        CXCallController().request(CXTransaction(action: CXAnswerCallAction(call: id))) { error in
            if let error { AppLog.shared.note(.error, "проверка: CallKit не принял ответ — \(error.localizedDescription)") }
        }
    }
}
#endif
