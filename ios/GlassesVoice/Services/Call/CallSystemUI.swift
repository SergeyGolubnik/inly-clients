//
//  CallSystemUI.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: системный звонок глазами CallEngine — сообщить системе о входящем и исходящем, о соединении, разговоре
//  и конце; действия пользователя на системном экране, заблокированном iPhone, гарнитуре, часах и в машине приходят
//  обратно делегату. Боевая реализация — CallKitBridge (CXProvider), тесты — FakeCallSystemUI.
//  Зачем: план «Общение», фаза 5 — CallKit без CallKit в тестах движка; без системного звонка (Китай, флаг выключен)
//  движок работает как в TF-1.
//  Связи: CallEngine (+System), CallKitBridge, VoIPPushService.
//

import Foundation

/// Системный звонок (CallKit).
@MainActor
protocol CallSystemUI: AnyObject {
    /// Получатель действий системы (движок звонков).
    var delegate: (any CallSystemUIDelegate)? { get set }
    /// Исходящий: просит систему начать звонок; ошибка — система отказала.
    func startOutgoing(id: UUID, name: String, handle: String?) async throws
    /// Входящий: сообщает системе сразу (VoIP-пуш обязан закончиться этим вызовом); `completion` — с ошибкой, если
    /// система не показала звонок (режим «Не беспокоить», блок номера, уже идёт звонок).
    func reportIncoming(id: UUID, name: String, handle: String?, completion: @escaping (Error?) -> Void)
    /// Исходящий соединяется (звоним собеседнику).
    func reportConnecting(id: UUID)
    /// Разговор начался.
    func reportConnected(id: UUID)
    /// Пользователь завершил звонок в приложении — система тоже завершает его у себя.
    func requestEnd(id: UUID)
    /// Пользователь выключил или включил микрофон в приложении — система показывает то же.
    func requestMute(id: UUID, muted: Bool)
    /// Пользователь снял звонок с удержания в приложении — система возвращает ему звук (12.10: сама iOS этого не делает).
    func requestHold(id: UUID, onHold: Bool)
    /// Звонок закончился не по действию системы (собеседник, сервер, сеть, отказ).
    func reportEnded(id: UUID, reason: CallEndReason)
    /// Видео в звонке включилось или нет — система показывает «видеозвонок» (план 2026-10-17-video-calls).
    func reportVideo(id: UUID, hasVideo: Bool)
}

/// Система без видео (фейки тестов): сообщение о видео ничего не делает.
extension CallSystemUI {
    /// Видео в звонке — не показывается.
    func reportVideo(id: UUID, hasVideo: Bool) {}
}
