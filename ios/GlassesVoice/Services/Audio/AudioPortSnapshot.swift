//
//  AudioPortSnapshot.swift
//  Inly · Сервисы / Аудио
//
//  Что делает: снимок порта аудиосессии (тип, имя, uid) как значение — без `AVAudioSession`.
//  Зачем: чистые функции выбора звука проверяются тестами на реальных именах из журналов (ERR-0038, фаза 5).
//  Связи: CallAudioRouteCatalog, CallEngine (`audioInputs`), CallAudioRouteCatalogTests.
//

import AVFoundation

/// Снимок порта без `AVAudioSession` (тесты и чистые функции).
struct AudioPortSnapshot: Equatable {
    /// Тип порта.
    let type: AVAudioSession.Port
    /// Имя устройства.
    let name: String
    /// Идентификатор порта.
    let uid: String

    /// Снимок из готовых значений.
    init(type: AVAudioSession.Port, name: String, uid: String) {
        self.type = type
        self.name = name
        self.uid = uid
    }

    /// Снимок порта сессии.
    init(_ port: AVAudioSessionPortDescription) {
        self.init(type: port.portType, name: port.portName, uid: port.uid)
    }
}
