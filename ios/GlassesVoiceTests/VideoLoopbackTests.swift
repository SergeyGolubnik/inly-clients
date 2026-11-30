//
//  VideoLoopbackTests.swift
//  Inly · Тесты видео (спайк Ф12)
//
//  Что делает: петля WebRTC на синтетических кадрах — кадры доходят до получателя, ICE соединяется, аудиосессия не
//  меняется, WebRTC не активирует звук; «немое» аудиоустройство только отвечает «готово».
//  Зачем: спайк Ф12 плана «Общение» (17.10, `plans/2026-10-17-webrtc-spike.md`): изоляция `RTCAudioSession` и видео
//  без камеры и сервера — на симуляторе.
//  Связи: VideoLoopback, SyntheticFrameCapturer, SilentAudioDevice, VideoAudioIsolation, AudioSessionSnapshot.
//

#if VIDEO_CALLS
import AVFoundation
import XCTest
@testable import GlassesVoice

/// Петля видео WebRTC.
final class VideoLoopbackTests: XCTestCase {
    /// Синтетические кадры доходят, аудиосессия не меняется, звук WebRTC выключен.
    func testSyntheticLoopbackDeliversFramesAndLeavesAudioAlone() async {
        // Аудиосессия до фабрики WebRTC.
        let before = AudioSessionSnapshot.current()
        let result = await VideoLoopback().run(source: .synthetic, seconds: 3)
        XCTAssertNil(result.failure)
        XCTAssertGreaterThan(result.framesReceived, 10, "\(result.stats)")
        XCTAssertEqual([result.width, result.height], [640, 360])
        XCTAssertNotNil(result.connectSeconds)
        XCTAssertTrue(result.audioUnchanged)
        XCTAssertTrue(result.audioIsolated)
        XCTAssertEqual(AudioSessionSnapshot.current(), before, "the factory and the loop left the audio session as it was")
    }

    /// «Немое» устройство: всё «запускается», ничего не открывается.
    func testSilentAudioDeviceOnlyReportsReady() {
        let device = SilentAudioDevice()
        XCTAssertTrue(device.initializePlayout() && device.startPlayout() && device.initializeRecording() && device.startRecording())
        XCTAssertTrue(device.isPlaying && device.isRecording)
        XCTAssertTrue(device.terminateDevice())
        XCTAssertFalse(device.isPlaying || device.isRecording || device.isInitialized)
    }
}
#endif
