//
//  VoiceAudioFile.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: звук голосового сообщения для перевода — файл записи (AAC m4a и любой формат AVAudioFile) → PCM16 24 кГц
//  моно (вход сессии перевода); PCM16 24 кГц перевода без тишины по краям → файл WAV рядом с оригиналом (его играет
//  VoicePlayer).
//  Зачем: план 2026-10-17-finish-2.1, Ф6 (вопрос 27, ADR-0044): голосовое переводится той же сессией, что живой
//  переводчик, а она принимает и отдаёт только PCM16 24 кГц.
//  Связи: VoiceMessageTranslator, MessagesService+VoiceTranslation, AttachmentFiles; тесты VoiceTranslationTests.
//

import AVFoundation
import Foundation

/// Перевод звука голосового между файлом и PCM16 24 кГц.
enum VoiceAudioFile {
    /// Частота сессии перевода (Гц).
    static let sampleRate: Double = 24_000

    /// Ошибка чтения или записи.
    enum Failure: Error {
        /// Файл не открылся или формат не перевести.
        case unreadable
    }

    /// PCM16 24 кГц моно из файла `url` (little-endian, без заголовка).
    static func pcm16(from url: URL) throws -> Data {
        let file = try AVAudioFile(forReading: url)
        // Формат на выходе: Int16, 24 кГц, моно, без перемежения.
        guard let target = AVAudioFormat(commonFormat: .pcmFormatInt16, sampleRate: sampleRate, channels: 1, interleaved: true),
              let converter = AVAudioConverter(from: file.processingFormat, to: target) else { throw Failure.unreadable }
        // Весь файл в буфер исходного формата.
        let frames = AVAudioFrameCount(file.length)
        guard frames > 0, let source = AVAudioPCMBuffer(pcmFormat: file.processingFormat, frameCapacity: frames) else { throw Failure.unreadable }
        try file.read(into: source)
        // Буфер на выходе с запасом на смену частоты.
        let capacity = AVAudioFrameCount(Double(frames) * sampleRate / file.processingFormat.sampleRate) + 1024
        guard let output = AVAudioPCMBuffer(pcmFormat: target, frameCapacity: capacity) else { throw Failure.unreadable }
        var supplied = false
        var error: NSError?
        let status = converter.convert(to: output, error: &error) { _, outStatus in
            if supplied {
                outStatus.pointee = .endOfStream
                return nil
            }
            supplied = true
            outStatus.pointee = .haveData
            return source
        }
        guard status != .error, error == nil, let samples = output.int16ChannelData else { throw Failure.unreadable }
        return Data(bytes: samples[0], count: Int(output.frameLength) * MemoryLayout<Int16>.size)
    }

    /// Длительность PCM16 24 кГц моно (с).
    static func seconds(of pcm16: Data) -> Double {
        Double(pcm16.count / MemoryLayout<Int16>.size) / sampleRate
    }

    /// Порог речи: среднеквадратичная громкость окна 20 мс в единицах PCM16 (тишина модели — десятки, речь — тысячи).
    static let speechLevel: Double = 300
    /// Запас тишины вокруг речи после обрезки (с).
    static let speechPadding: Double = 0.25

    /// PCM16 24 кГц без тишины в начале и в конце (запас `speechPadding`); речи нет — запись как есть.
    /// Зачем: перевод голосового 19.10 на iPhone 14 — 16,4 с звука, речь 0,7–7,6 с: модель досылает тишину, пока
    /// закрывается сессия, и слушатель ждал конца 9 с (Ф8).
    static func trimmingSilence(_ pcm16: Data) -> Data {
        // Отсчёты записи.
        let samples = pcm16.withUnsafeBytes { Array($0.bindMemory(to: Int16.self)) }
        // Окно 20 мс.
        let window = Int(sampleRate / 50)
        // Окна с речью: первое и последнее.
        var first: Int?
        var last: Int?
        var start = 0
        while start + window <= samples.count {
            // Громкость окна.
            var energy = 0.0
            for sample in samples[start..<(start + window)] { energy += Double(sample) * Double(sample) }
            if (energy / Double(window)).squareRoot() > speechLevel {
                if first == nil { first = start }
                last = start + window
            }
            start += window
        }
        guard let first, let last else { return pcm16 }
        // Границы с запасом.
        let pad = Int(sampleRate * speechPadding)
        let from = max(0, first - pad)
        let to = min(samples.count, last + pad)
        return pcm16.subdata(in: (from * 2)..<(to * 2))
    }

    /// Файл WAV из PCM16 24 кГц моно (заголовок RIFF 44 байта + данные).
    static func wav(from pcm16: Data) -> Data {
        // Размеры частей файла.
        let dataSize = UInt32(pcm16.count)
        let byteRate = UInt32(sampleRate) * 2
        var header = Data()
        header.append(contentsOf: Array("RIFF".utf8))
        header.append(littleEndian: 36 + dataSize)
        header.append(contentsOf: Array("WAVEfmt ".utf8))
        header.append(littleEndian: UInt32(16))
        header.append(littleEndian: UInt16(1))
        header.append(littleEndian: UInt16(1))
        header.append(littleEndian: UInt32(sampleRate))
        header.append(littleEndian: byteRate)
        header.append(littleEndian: UInt16(2))
        header.append(littleEndian: UInt16(16))
        header.append(contentsOf: Array("data".utf8))
        header.append(littleEndian: dataSize)
        return header + pcm16
    }
}

/// Запись чисел little-endian в заголовок WAV.
private extension Data {
    /// Добавляет `value` байтами little-endian.
    mutating func append<T: FixedWidthInteger>(littleEndian value: T) {
        Swift.withUnsafeBytes(of: value.littleEndian) { append(contentsOf: $0) }
    }
}
