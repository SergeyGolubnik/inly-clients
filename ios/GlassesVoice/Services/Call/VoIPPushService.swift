//
//  VoIPPushService.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: VoIP-пуши PushKit — регистрирует приложение (токен уходит на сервер полем `voip_token` профиля пушей,
//  только после согласия v4) и передаёт входящий звонок движку, который обязан тут же сообщить о нём CallKit
//  (iOS 13+ завершает приложение, если VoIP-пуш не закончился звонком в CallKit).
//  Зачем: план «Общение», фаза 5 — Сова↔Сова звонит на заблокированном iPhone и при выгруженном приложении; реестр
//  создаётся при каждом запуске (контейнер), иначе пуш, разбудивший приложение, некому принять.
//  Связи: AppContainer (запуск, проводка к CallEngine и PushService), CallIncomingPush, CallEngine (+Incoming), PushService.
//

import Foundation
import PushKit

/// Приём VoIP-пушей.
@MainActor
final class VoIPPushService: NSObject {
    /// Входящий звонок (nil — пуш без звонка): получатель обязан сообщить CallKit и вызвать завершение.
    var onIncoming: ((CallIncomingPush?, @escaping () -> Void) -> Void)?
    /// Групповой звонок (C-0071): true — пуш принят им (сообщит CallKit и вызовет завершение сам).
    var onGroupIncoming: (([AnyHashable: Any], @escaping () -> Void) -> Bool)?
    /// Токен PushKit в hex (nil — iOS его отозвала).
    var onToken: ((String?) -> Void)?
    /// Токен PushKit в hex, выданный iOS при этом запуске (nil — ещё нет или отозван).
    private(set) var token: String?
    /// Реестр PushKit (nil — не запущен).
    private var registry: PKPushRegistry?

    /// Включает приём VoIP-пушей (повторный вызов ничего не делает).
    func start() {
        guard registry == nil else { return }
        // Реестр на главной очереди: делегат сразу на главном акторе.
        let registry = PKPushRegistry(queue: .main)
        registry.delegate = self
        registry.desiredPushTypes = [.voIP]
        self.registry = registry
        AppLog.shared.note(.talk, "звонки: VoIP-пуши включены")
    }

    /// Выключает приём (сервер выключил CallKit, магазин — Китай): токен отзывается.
    func stop() {
        guard let registry else { return }
        registry.desiredPushTypes = []
        self.registry = nil
        token = nil
        onToken?(nil)
        AppLog.shared.note(.talk, "звонки: VoIP-пуши выключены")
    }

    /// Токен в hex (как его ждёт сервер).
    nonisolated static func hex(_ token: Data) -> String {
        token.map { String(format: "%02x", $0) }.joined()
    }
}

/// Делегат PushKit (главная очередь).
extension VoIPPushService: PKPushRegistryDelegate {
    /// iOS выдала или обновила токен.
    nonisolated func pushRegistry(_ registry: PKPushRegistry, didUpdate pushCredentials: PKPushCredentials, for type: PKPushType) {
        // Токен в hex.
        let token = Self.hex(pushCredentials.token)
        MainActor.assumeIsolated {
            self.token = token
            onToken?(token)
        }
    }

    /// iOS отозвала токен.
    nonisolated func pushRegistry(_ registry: PKPushRegistry, didInvalidatePushTokenFor type: PKPushType) {
        MainActor.assumeIsolated {
            token = nil
            onToken?(nil)
        }
    }

    /// Входящий VoIP-пуш: звонок — движку (он сообщает CallKit), завершение — после сообщения.
    nonisolated func pushRegistry(_ registry: PKPushRegistry, didReceiveIncomingPushWith payload: PKPushPayload, for type: PKPushType,
                                  completion: @escaping () -> Void) {
        // Тело пуша.
        let fields = payload.dictionaryPayload
        MainActor.assumeIsolated {
            if let onGroupIncoming, onGroupIncoming(fields, completion) { return }
            // Звонок из пуша.
            let push = CallIncomingPush.parse(fields)
            AppLog.shared.note(.talk, "звонки: VoIP-пуш \(push.map { "звонка \($0.callID.prefix(8))" } ?? "без звонка")")
            if let onIncoming { onIncoming(push, completion) } else { completion() }
        }
    }
}
