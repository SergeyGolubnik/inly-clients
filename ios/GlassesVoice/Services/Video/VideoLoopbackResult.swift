//
//  VideoLoopbackResult.swift
//  Inly · Сервисы / Видео
//
//  Что делает: итог петли видео — кадры, размер, время соединения и первого кадра, не изменилась ли аудиосессия,
//  отказ.
//  Зачем: спайк Ф12 (17.10): ответы на вопросы точки проверки одной строкой — юнит-тест, отладочный раздел, журнал.
//  Связи: VideoLoopback, VideoProbeViewModel (DEBUG); VideoLoopbackTests.
//

#if VIDEO_CALLS
import Foundation

/// Итог петли видео.
struct VideoLoopbackResult: Equatable {
    /// Кадров принято получателем.
    let framesReceived: Int
    /// Ширина последнего кадра.
    let width: Int
    /// Высота последнего кадра.
    let height: Int
    /// Секунд до соединения ICE (nil — не соединилось).
    let connectSeconds: Double?
    /// Секунд до первого принятого кадра (nil — кадров не было).
    let firstFrameSeconds: Double?
    /// Аудиосессия до и после петли одинакова.
    let audioUnchanged: Bool
    /// WebRTC не активировал аудиосессию и звук у него запрещён.
    let audioIsolated: Bool
    /// Статистика WebRTC: кодек, кадров закодировано, отправлено, принято, декодировано (для разбора).
    var stats = ""
    /// Отказ (nil — петля прошла).
    let failure: String?
}
#endif
