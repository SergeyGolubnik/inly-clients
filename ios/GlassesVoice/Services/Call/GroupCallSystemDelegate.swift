//
//  GroupCallSystemDelegate.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: действия системы (CallKit) по групповому звонку — ответить, завершить, микрофон, звук включён и
//  выключен, сброс демона CallKit.
//  Зачем: провайдер CallKit у приложения один (CallKitBridge); звонки группы (C-0071) идут не в движок 1:1, а в
//  GroupCallRinger — по UUID из `CallKitBridge.groupCalls`.
//  Связи: CallKitBridge (+Provider), GroupCallRinger.
//

import Foundation

/// Получатель действий CallKit по групповым звонкам.
@MainActor
protocol GroupCallSystemDelegate: AnyObject {
    /// «Ответить»: занять системный звонок синхронно, затем дождаться входа в комнату.
    func groupAnswer(id: UUID) -> Task<Bool, Never>?
    /// «Завершить» / «Отклонить» на системном экране, гарнитуре, часах.
    func groupEnd(id: UUID)
    /// Микрофон на системном экране.
    func groupMute(id: UUID, muted: Bool)
    /// Система включила аудиосессию звонка.
    func groupAudioActivated()
    /// Система выключила аудиосессию звонка.
    func groupAudioDeactivated()
    /// Демон CallKit сбросил звонки.
    func groupReset()
}
