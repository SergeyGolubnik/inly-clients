//
//  VoiceMessageTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: голосовое сообщение — длительность записи (PCM16 24 кГц ↔ файл WAV) и проигрывание тем же
//  проигрывателем, что в чате: старт, пауза, продолжение, скорости, конец.
//  Зачем: H-0043 — сценарий F10 С3 («голосовое: длительность и воспроизведение одинаковы»): у iOS не было теста.
//  Связи: VoiceAudioFile, VoicePlayer, ChatAttachment (подпись длительности).
//

import AVFoundation
import XCTest
@testable import GlassesVoice

/// Тесты голосовых сообщений.
@MainActor
final class VoiceMessageTests: XCTestCase {
    /// Файл записи теста.
    private var url: URL!

    /// Файл во временной папке удаляется.
    override func tearDown() {
        if let url { try? FileManager.default.removeItem(at: url) }
        super.tearDown()
    }

    /// С3 · Длительность записи и файла та же, проигрыватель её играет, ставит на паузу и меняет скорость (H-0043).
    func test_С3_VoiceDurationAndPlayback() throws {
        // Запись 2 с: PCM16 24 кГц моно.
        let seconds = 2.0
        let pcm = Data(repeating: 0x11, count: Int(seconds * VoiceAudioFile.sampleRate) * MemoryLayout<Int16>.size)
        XCTAssertEqual(VoiceAudioFile.seconds(of: pcm), seconds, accuracy: 0.001)
        // Файл WAV рядом (как у голосового в чате).
        url = FileManager.default.temporaryDirectory.appendingPathComponent("voice-\(UUID().uuidString).wav")
        try VoiceAudioFile.wav(from: pcm).write(to: url)
        let file = try AVAudioFile(forReading: url)
        XCTAssertEqual(Double(file.length) / file.processingFormat.sampleRate, seconds, accuracy: 0.01,
                       "длительность файла — та же, что у записи")
        // Подпись в пузыре считает по длительности.
        let attachment = ChatAttachment(kind: .voice, mime: "audio/mp4", size: pcm.count, durationMs: 2_000, localFile: "v.wav")
        XCTAssertEqual(attachment.detailText, "0:02")
        // Проигрывание: одно за раз, пауза, продолжение, скорость, конец.
        let player = VoicePlayer()
        XCTAssertTrue(player.toggle(id: "m1", url: url), "файл открывается")
        XCTAssertEqual(player.playingID, "m1")
        XCTAssertTrue(player.toggle(id: "m1", url: url))
        XCTAssertEqual(player.pausedID, "m1", "повторное касание — пауза")
        XCTAssertNil(player.playingID)
        XCTAssertTrue(player.toggle(id: "m1", url: url))
        XCTAssertEqual(player.playingID, "m1", "продолжение с того же места")
        player.cycleRate()
        XCTAssertEqual(player.rate, 1.5)
        player.cycleRate()
        XCTAssertEqual(player.rate, 2)
        player.stop()
        XCTAssertNil(player.playingID)
        XCTAssertNil(player.pausedID)
        XCTAssertEqual(player.progress, 0)
    }

    /// С3 · Обрезка тишины: без речи — запись как есть; речь в середине — короче, речь и запас на месте (H-0043).
    func test_С3_SilenceTrimmingKeepsSpeechLength() {
        // Одна секунда отсчётов PCM16.
        let second = Int(VoiceAudioFile.sampleRate) * MemoryLayout<Int16>.size
        // Запись только из тишины — возвращается целиком.
        let silence = Data(repeating: 0, count: second)
        XCTAssertEqual(VoiceAudioFile.trimmingSilence(silence).count, silence.count)
        // 1 с тишины + 1 с речи (громкость 0x1111 — выше порога) + 1 с тишины.
        var recording = Data(repeating: 0, count: second)
        recording.append(Data(repeating: 0x11, count: second))
        recording.append(Data(repeating: 0, count: second))
        let trimmed = VoiceAudioFile.trimmingSilence(recording)
        XCTAssertLessThan(trimmed.count, recording.count, "тишина по краям срезана")
        // Речь 1 с и запас 0,25 с с каждой стороны.
        XCTAssertEqual(VoiceAudioFile.seconds(of: trimmed), 1.5, accuracy: 0.06)
    }
}
