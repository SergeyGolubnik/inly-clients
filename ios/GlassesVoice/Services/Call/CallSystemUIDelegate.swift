//
//  CallSystemUIDelegate.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: получатель действий системного звонка (CallKit): ответить, завершить, звук, удержание, включение и
//  выключение аудиосессии системой, сброс.
//  Зачем: план «Общение», фаза 5 — кнопки системного экрана, гарнитуры, часов и машины доходят до движка отсюда.
//  Связи: CallSystemUI, CallKitBridge+Provider, CallEngine (+System).
//

import Foundation

/// Получатель действий системного звонка.
@MainActor
protocol CallSystemUIDelegate: AnyObject {
    /// «Ответить» на системном экране, часах или в машине; false — ответить не удалось.
    func systemAnswer(id: UUID) async -> Bool
    /// «Завершить» или «Отклонить» на системном экране, гарнитуре, часах.
    func systemEnd(id: UUID)
    /// Микрофон на системном экране.
    func systemMute(id: UUID, muted: Bool)
    /// Удержание (входящий сотовый) и возврат.
    func systemHold(id: UUID, onHold: Bool)
    /// Система включила аудиосессию звонка — можно запускать звук.
    func systemAudioActivated()
    /// Система выключила аудиосессию звонка (конец, удержание).
    func systemAudioDeactivated()
    /// Система сбросила все звонки (перезапуск провайдера).
    func systemReset()
}
