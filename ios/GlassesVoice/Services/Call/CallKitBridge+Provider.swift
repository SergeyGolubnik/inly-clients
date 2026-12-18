//
//  CallKitBridge+Provider.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: делегат CXProvider — действия системы (ответить, завершить, звук, удержание) и включение/выключение
//  аудиосессии звонка передаются движку; исходящий подтверждается сразу (звонок создаёт движок), ответ — когда движок
//  подключился к серверу (иначе система включила бы звук звонку, которого нет).
//  Зачем: план «Общение», фаза 5 (§4.3): кнопки гарнитуры, часов и машины во время звонка обрабатывает CallKit —
//  движок получает их отсюда, а не через AppCommandRouter (иначе двойное завершение).
//  Связи: CallKitBridge, CallSystemUIDelegate (CallEngine).
//

import AVFoundation
import CallKit

/// Делегат провайдера: очередь — главная (`setDelegate(_:queue: nil)`).
extension CallKitBridge: CXProviderDelegate {
    /// Система сбросила звонки (перезапуск демона CallKit).
    nonisolated func providerDidReset(_ provider: CXProvider) {
        MainActor.assumeIsolated {
            log.note(.talk, "звонок: CallKit сбросил звонки")
            let hadGroup = !groupCalls.isEmpty
            for id in calls { forget(id) }
            groupAudio = false
            delegate?.systemReset()
            if hadGroup { groupDelegate?.groupReset() }
        }
    }

    /// Исходящий: сессия под звонок и подтверждение (сервер и реле — уже у движка).
    nonisolated func provider(_ provider: CXProvider, perform action: CXStartCallAction) {
        MainActor.assumeIsolated {
            prepareAudioSession()
            provider.reportOutgoingCall(with: action.callUUID, startedConnectingAt: nil)
            action.fulfill()
        }
    }

    /// «Ответить»: сессия под звонок, движок отвечает серверу; подтверждение — после ответа.
    nonisolated func provider(_ provider: CXProvider, perform action: CXAnswerCallAction) {
        MainActor.assumeIsolated {
            prepareAudioSession()
            if groupCalls.contains(action.callUUID) {
                // Групповой (C-0071): вход в комнату — у менеджера групповых звонков.
                guard let answer = groupDelegate?.groupAnswer(id: action.callUUID) else {
                    action.fail()
                    return
                }
                Task { @MainActor in
                    if await answer.value { action.fulfill() } else { action.fail() }
                }
                return
            }
            // Движок, которому передаётся ответ.
            let delegate = self.delegate
            Task { @MainActor in
                if await delegate?.systemAnswer(id: action.callUUID) == true { action.fulfill() } else { action.fail() }
            }
        }
    }

    /// «Завершить» / «Отклонить» на системном экране, гарнитуре, часах (или подтверждение нашего `requestEnd`).
    nonisolated func provider(_ provider: CXProvider, perform action: CXEndCallAction) {
        MainActor.assumeIsolated {
            // Звонок завершает приложение само (`requestEnd`) — движок уже знает.
            let fromApp = ending.contains(action.callUUID)
            let isGroup = groupCalls.contains(action.callUUID)
            forget(action.callUUID)
            if !fromApp { if isGroup { groupDelegate?.groupEnd(id: action.callUUID) } else { delegate?.systemEnd(id: action.callUUID) } }
            action.fulfill()
        }
    }

    /// Микрофон на системном экране.
    nonisolated func provider(_ provider: CXProvider, perform action: CXSetMutedCallAction) {
        MainActor.assumeIsolated {
            if groupCalls.contains(action.callUUID) {
                groupDelegate?.groupMute(id: action.callUUID, muted: action.isMuted)
            } else {
                delegate?.systemMute(id: action.callUUID, muted: action.isMuted)
            }
            action.fulfill()
        }
    }

    /// Удержание: входящий сотовый (или «Удержать» на системном экране) и возврат.
    nonisolated func provider(_ provider: CXProvider, perform action: CXSetHeldCallAction) {
        MainActor.assumeIsolated {
            if !groupCalls.contains(action.callUUID) { delegate?.systemHold(id: action.callUUID, onHold: action.isOnHold) }
            action.fulfill()
        }
    }

    /// Действие не успело выполниться — в журнал (система сама решит, что делать дальше).
    nonisolated func provider(_ provider: CXProvider, timedOutPerforming action: CXAction) {
        MainActor.assumeIsolated {
            log.note(.talk, "звонок: CallKit — время действия вышло (\(type(of: action)))")
        }
    }

    /// Система включила аудиосессию звонка — движок запускает звук.
    nonisolated func provider(_ provider: CXProvider, didActivate audioSession: AVAudioSession) {
        MainActor.assumeIsolated {
            log.note(.audio, "звонок: CallKit включил звук")
            // Групповой звонок (C-0071) — звук LiveKit; иначе — движок 1:1.
            groupAudio = !groupCalls.isEmpty
            if groupAudio { groupDelegate?.groupAudioActivated() } else { delegate?.systemAudioActivated() }
        }
    }

    /// Система выключила аудиосессию звонка — движок останавливает звук.
    nonisolated func provider(_ provider: CXProvider, didDeactivate audioSession: AVAudioSession) {
        MainActor.assumeIsolated {
            log.note(.audio, "звонок: CallKit выключил звук")
            if groupAudio { groupDelegate?.groupAudioDeactivated() } else { delegate?.systemAudioDeactivated() }
            groupAudio = false
        }
    }
}
