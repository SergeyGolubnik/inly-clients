//
//  CallVideoContext.swift
//  Inly · Сервисы / Видео
//
//  Что делает: что видеосессии нужно от звонка — id, роль (предложение SDP делает только звонящий), отправка
//  сигналов, ICE-серверы с сервера, переключение звука на «Динамик» при включённой камере.
//  Зачем: план 2026-10-17-video-calls (Ф3): видеосессия живёт поверх сервера звонка, но не знает CallEngine —
//  тесты подменяют всё замыканиями.
//  Связи: CallEngine+Video (собирает), VideoCallSession (использует).
//

import Foundation

/// Связь видеосессии со звонком.
struct CallVideoContext {
    /// Id звонка на сервере.
    let callID: String
    /// Я звонящий: делаю предложение SDP и решаю транспорт (§4.10).
    let isCaller: Bool
    /// Сигнал собеседнику через сервер (главный поток).
    let send: @MainActor (CallCommand) -> Void
    /// ICE-серверы звонка.
    let iceServers: @MainActor () async throws -> VideoIceConfig
    /// Камера включилась: звук звонка — на «Динамик», если он был «у уха» (как в мессенджерах).
    let cameraStarted: @MainActor () -> Void
    /// WebRTC не соединился: голоса нет — звонок завершается (ADR-015).
    var mediaFailed: @MainActor () -> Void = {}
}
