//
//  SilentAudioDevice.swift
//  Inly · Сервисы / Видео
//
//  Что делает: «немое» аудиоустройство для WebRTC — сообщает, что всё запущено, но не открывает ни микрофон, ни
//  динамик и не трогает `AVAudioSession`.
//  Зачем: план «Общение» Ф12 (спайк 17.10): в петле видео звук звонка ведёт `WebRTCCallAudio` (аудиосессия звонка,
//  маршруты); штатный аудиомодуль WebRTC при создании фабрики
//  сам настраивает аудиосессию — с этим устройством он не создаётся вовсе.
//  Связи: VideoPeerFactory (фабрика с этим устройством), VideoAudioIsolation; VideoLoopbackTests.
//

#if VIDEO_CALLS
import Foundation
import WebRTC

/// Аудиоустройство WebRTC без звука.
final class SilentAudioDevice: NSObject, RTCAudioDevice {
    /// Частота, о которой устройство сообщает WebRTC (звук не идёт — значение условное).
    private static let sampleRate = 48_000.0
    /// Длительность буфера, о которой сообщает устройство (секунды).
    private static let bufferDuration = 0.01

    /// Частота входа.
    var deviceInputSampleRate: Double { Self.sampleRate }
    /// Буфер входа.
    var inputIOBufferDuration: TimeInterval { Self.bufferDuration }
    /// Каналы входа.
    var inputNumberOfChannels: Int { 1 }
    /// Задержка входа.
    var inputLatency: TimeInterval { 0 }
    /// Частота выхода.
    var deviceOutputSampleRate: Double { Self.sampleRate }
    /// Буфер выхода.
    var outputIOBufferDuration: TimeInterval { Self.bufferDuration }
    /// Каналы выхода.
    var outputNumberOfChannels: Int { 1 }
    /// Задержка выхода.
    var outputLatency: TimeInterval { 0 }
    /// Устройство «готово».
    private(set) var isInitialized = false
    /// Вывод «готов».
    private(set) var isPlayoutInitialized = false
    /// Вывод «идёт».
    private(set) var isPlaying = false
    /// Запись «готова».
    private(set) var isRecordingInitialized = false
    /// Запись «идёт».
    private(set) var isRecording = false

    /// «Готовит» устройство: делегат не нужен — данных не будет.
    func initialize(with delegate: RTCAudioDeviceDelegate) -> Bool {
        isInitialized = true
        return true
    }

    /// Снимает «готовность».
    func terminateDevice() -> Bool {
        isInitialized = false
        isPlaying = false
        isRecording = false
        return true
    }

    /// «Готовит» вывод.
    func initializePlayout() -> Bool {
        isPlayoutInitialized = true
        return true
    }

    /// «Запускает» вывод — динамик не открывается.
    func startPlayout() -> Bool {
        isPlaying = true
        return true
    }

    /// «Останавливает» вывод.
    func stopPlayout() -> Bool {
        isPlaying = false
        return true
    }

    /// «Готовит» запись.
    func initializeRecording() -> Bool {
        isRecordingInitialized = true
        return true
    }

    /// «Запускает» запись — микрофон не открывается.
    func startRecording() -> Bool {
        isRecording = true
        return true
    }

    /// «Останавливает» запись.
    func stopRecording() -> Bool {
        isRecording = false
        return true
    }
}
#endif
