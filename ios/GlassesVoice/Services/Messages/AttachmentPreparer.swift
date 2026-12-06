//
//  AttachmentPreparer.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: готовит вложение к отправке и кладёт файл в папку вложений: фото — JPEG (большая сторона ≤ 2048 px,
//  «HD» — 4096), видео — MP4 H.264 (среднее качество, «HD» — 1080p), документ — копия с именем и типом, голосовое —
//  копия записи; размер файла не больше предела сервера.
//  Зачем: Ф9b (решения 16.10 в plans/2026-10-16-attachments.md): меньше трафика и места на сервере, один формат на вид.
//  Связи: ContactChatViewModel+Attachments, AttachmentFiles, ChatAttachment, AttachmentPrepareError.
//

import AVFoundation
import UIKit
import UniformTypeIdentifiers

/// Подготовка вложений.
@MainActor
struct AttachmentPreparer {
    /// Файлы вложений.
    let files: AttachmentFiles
    /// Предел файла, байт (с сервера).
    let maxBytes: Int

    /// Фото → JPEG в папке.
    func photo(_ image: UIImage, hd: Bool) throws -> ChatAttachment {
        // Большая сторона после уменьшения.
        let limit: CGFloat = hd ? 4096 : 2048
        let scaled = Self.scaled(image, maxSide: limit)
        guard let data = scaled.jpegData(compressionQuality: hd ? 0.9 : 0.8) else { throw AttachmentPrepareError.unreadable }
        guard data.count <= maxBytes else { throw AttachmentPrepareError.tooLarge(maxBytes) }
        let name = try files.write(data, extension: "jpg")
        return ChatAttachment(kind: .image, mime: "image/jpeg", size: data.count, width: Int(scaled.size.width * scaled.scale),
                              height: Int(scaled.size.height * scaled.scale), localFile: name)
    }

    /// Картинка превью ссылки (C-0053, ADR-073) → JPEG ≤ 600 px по большей стороне и ≤ 150 КБ.
    func linkImage(_ data: Data) throws -> ChatAttachment {
        guard let image = UIImage(data: data) else { throw AttachmentPrepareError.unreadable }
        let scaled = Self.scaled(image, maxSide: 600)
        guard let jpeg = [0.8, 0.65, 0.5].lazy.compactMap({ scaled.jpegData(compressionQuality: $0) })
            .first(where: { $0.count <= 150 * 1024 }) else { throw AttachmentPrepareError.tooLarge(150 * 1024) }
        let name = try files.write(jpeg, extension: "jpg")
        return ChatAttachment(kind: .image, mime: "image/jpeg", size: jpeg.count, width: Int(scaled.size.width * scaled.scale),
                              height: Int(scaled.size.height * scaled.scale), localFile: name)
    }

    /// Фото из данных галереи (HEIC, PNG, JPEG) → JPEG.
    func photo(data: Data, hd: Bool) throws -> ChatAttachment {
        guard let image = UIImage(data: data) else { throw AttachmentPrepareError.unreadable }
        return try photo(image, hd: hd)
    }

    /// Видео → MP4 в папке.
    func video(_ source: URL, hd: Bool) async throws -> ChatAttachment {
        let asset = AVURLAsset(url: source)
        // Временный файл сжатого видео.
        let output = FileManager.default.temporaryDirectory.appendingPathComponent("video-\(UUID().uuidString).mp4")
        guard let session = AVAssetExportSession(asset: asset, presetName: hd ? AVAssetExportPreset1920x1080 : AVAssetExportPresetMediumQuality) else {
            throw AttachmentPrepareError.unreadable
        }
        try await session.export(to: output, as: .mp4)
        defer { try? FileManager.default.removeItem(at: output) }
        // Размер, длительность и кадр.
        let size = (try? FileManager.default.attributesOfItem(atPath: output.path)[.size] as? Int) ?? 0
        guard size > 0 else { throw AttachmentPrepareError.unreadable }
        guard size <= maxBytes else { throw AttachmentPrepareError.tooLarge(maxBytes) }
        let duration = try await AVURLAsset(url: output).load(.duration)
        let dimensions = try await Self.dimensions(of: AVURLAsset(url: output))
        let name = try files.copy(from: output)
        return ChatAttachment(kind: .video, mime: "video/mp4", size: size, durationMs: Int(duration.seconds * 1000),
                              width: dimensions.map { Int($0.width) }, height: dimensions.map { Int($0.height) }, localFile: name)
    }

    /// Документ (из «Файлов», доступ по security scope) → копия в папке.
    func document(_ source: URL) throws -> ChatAttachment {
        // Доступ к файлу вне песочницы.
        let scoped = source.startAccessingSecurityScopedResource()
        defer { if scoped { source.stopAccessingSecurityScopedResource() } }
        let size = (try? FileManager.default.attributesOfItem(atPath: source.path)[.size] as? Int) ?? 0
        guard size > 0 else { throw AttachmentPrepareError.unreadable }
        guard size <= maxBytes else { throw AttachmentPrepareError.tooLarge(maxBytes) }
        let name = try files.copy(from: source, fileName: source.lastPathComponent)
        // Размер — по копии: файл мог измениться после проверки, и сервер ждал бы недостающие байты (C-0064, 02.12).
        let copied = (try? FileManager.default.attributesOfItem(atPath: files.url(for: name).path)[.size] as? Int) ?? 0
        guard copied > 0 else { throw AttachmentPrepareError.unreadable }
        guard copied <= maxBytes else { throw AttachmentPrepareError.tooLarge(maxBytes) }
        let mime = UTType(filenameExtension: source.pathExtension)?.preferredMIMEType ?? "application/octet-stream"
        return ChatAttachment(kind: .file, mime: mime, name: source.lastPathComponent, size: copied, localFile: name)
    }

    /// Голосовое из записи → копия в папке (запись удаляется).
    func voice(_ source: URL, durationMs: Int) throws -> ChatAttachment {
        defer { try? FileManager.default.removeItem(at: source) }
        let size = (try? FileManager.default.attributesOfItem(atPath: source.path)[.size] as? Int) ?? 0
        guard size > 0 else { throw AttachmentPrepareError.unreadable }
        guard size <= maxBytes else { throw AttachmentPrepareError.tooLarge(maxBytes) }
        let name = try files.copy(from: source)
        return ChatAttachment(kind: .voice, mime: "audio/mp4", size: size, durationMs: durationMs, localFile: name)
    }

    /// Видеокружок (C-0054, ADR-074) из записи (уже квадрат 400 px, VideoNoteRecorder) → копия в папке с признаком кружка;
    /// запись удаляется.
    func videoNote(_ source: URL, durationMs: Int) async throws -> ChatAttachment {
        defer { try? FileManager.default.removeItem(at: source) }
        let size = (try? FileManager.default.attributesOfItem(atPath: source.path)[.size] as? Int) ?? 0
        guard size > 0 else { throw AttachmentPrepareError.unreadable }
        guard size <= maxBytes else { throw AttachmentPrepareError.tooLarge(maxBytes) }
        let dimensions = try? await Self.dimensions(of: AVURLAsset(url: source))
        let side = VideoNoteRecorder.side
        let name = try files.copy(from: source)
        return ChatAttachment(kind: .video, mime: "video/mp4", size: size, durationMs: durationMs,
                              width: dimensions.map { Int($0.width) } ?? side,
                              height: dimensions.map { Int($0.height) } ?? side, localFile: name, videoNote: true)
    }

    /// Уменьшенная копия: большая сторона не больше `maxSide` px (меньшее — как есть).
    static func scaled(_ image: UIImage, maxSide: CGFloat) -> UIImage {
        // Размер в пикселях.
        let pixels = CGSize(width: image.size.width * image.scale, height: image.size.height * image.scale)
        let factor = min(1, maxSide / max(pixels.width, pixels.height))
        guard factor < 1 else { return image }
        let target = CGSize(width: (pixels.width * factor).rounded(), height: (pixels.height * factor).rounded())
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        return UIGraphicsImageRenderer(size: target, format: format).image { _ in image.draw(in: CGRect(origin: .zero, size: target)) }
    }

    /// Размер кадра видео с учётом поворота; nil — дорожки нет.
    static func dimensions(of asset: AVURLAsset) async throws -> CGSize? {
        guard let track = try await asset.loadTracks(withMediaType: .video).first else { return nil }
        let (size, transform) = try await track.load(.naturalSize, .preferredTransform)
        // Размер после поворота.
        let rotated = size.applying(transform)
        return CGSize(width: abs(rotated.width), height: abs(rotated.height))
    }
}
