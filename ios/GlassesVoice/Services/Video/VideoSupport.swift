//
//  VideoSupport.swift
//  Inly · Сервисы / Видео
//
//  Что делает: есть ли видео в этой сборке — WebRTC подключён (`VIDEO_CALLS_ENABLED=YES`, код под `#if VIDEO_CALLS`).
//  Зачем: план 2026-10-17-video-calls (Ф5): модели экранов решают, показывать ли «Видеозвонок», без `#if` в коде экранов.
//  Связи: ContactChatViewModel, Configuration/Features.xcconfig.
//

import Foundation

/// Видео в сборке.
enum VideoSupport {
    /// WebRTC в сборке есть.
    static var isCompiled: Bool {
        #if VIDEO_CALLS
        return true
        #else
        return false
        #endif
    }
}
