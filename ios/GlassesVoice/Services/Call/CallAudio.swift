//
//  CallAudio.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: звук звонка глазами CallEngine — запустить/остановить звук, выбрать звук звонка и сессия под CallKit;
//  боевая реализация — `WebRTCCallAudio` (голос в WebRTC, ADR-015), сборка без видео — `NoCallAudio`.
//  Зачем: CallEngine тестируется на фейке без аудиосессии (FakeCallAudio); у звонка свой звук (AppContainer).
//  Связи: WebRTCCallAudio, NoCallAudio, CallAudioActivity, CallEngine.
//

import Foundation

/// Звук звонка.
@MainActor
protocol CallAudio: AnyObject {
    /// Звук запущен.
    var isRunning: Bool { get }
    /// iOS прервала звук или сменилось устройство (текст — для пользователя).
    var onInterrupted: ((String) -> Void)? { get set }
    /// Аудиосессией владеет система (CallKit): звук не вызывает `setActive` (фаза 5).
    var sessionOwnedBySystem: Bool { get set }
    /// Запускает звук: «Телефон» / «Динамик» / гарнитура.
    func start(route: CallAudioRoute) throws
    /// Звонок: пользователь выбрал звук — без смены режима сессии.
    func selectCallRoute(_ route: CallAudioRoute)
    /// Останавливает звук.
    func stop()
}

/// Идёт ли звук звонка (по нему настройки не дают удалять данные посреди разговора).
@MainActor
enum CallAudioActivity {
    /// Звук звонка сейчас идёт; выставляет `WebRTCCallAudio` в `start` и `stop`.
    static var isRunning = false
}

#if !VIDEO_CALLS
/// Сборка без видео: WebRTC не связан, звук звонка вести нечем — звука нет (и звонков в такой сборке нет).
@MainActor
final class NoCallAudio: CallAudio {
    /// Звук не идёт никогда.
    var isRunning = false
    /// Прерываний не бывает.
    var onInterrupted: ((String) -> Void)?
    /// Сессией звук не владеет.
    var sessionOwnedBySystem = false

    /// Ничего не делает.
    func start(route: CallAudioRoute) throws {}
    /// Ничего не делает.
    func selectCallRoute(_ route: CallAudioRoute) {}
    /// Ничего не делает.
    func stop() {}
}
#endif
