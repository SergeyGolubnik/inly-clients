//
//  AttachmentThumbnails.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: миниатюры вложений для пузырей: фото — уменьшенная копия (ImageIO, ≤ 480 px), видео — первый кадр
//  (AVAssetImageGenerator); готовые — в памяти по имени файла, считаются в фоне один раз.
//  Зачем: Ф9b — лента не читает с диска полные фото на каждом проходе; экран перерисовывается, когда миниатюра готова
//  (@Observable).
//  Связи: ContactChatViewModel (строки ленты), ContactMediaViewModel, AttachmentFiles.
//

import AVFoundation
import ImageIO
import Observation
import UIKit

/// Миниатюры вложений.
@MainActor
@Observable
final class AttachmentThumbnails {
    /// Готовые миниатюры по имени файла.
    private(set) var images: [String: UIImage] = [:]
    /// Считаются сейчас.
    @ObservationIgnored private var inFlight: Set<String> = []
    /// Файлы вложений.
    @ObservationIgnored private let files: AttachmentFiles?
    /// Сторона миниатюры, px.
    static let maxPixels: CGFloat = 480

    /// Миниатюры над папкой файлов (nil — без файлов: превью, тесты).
    init(files: AttachmentFiles?) {
        self.files = files
    }

    /// Миниатюра файла; нет — считается в фоне, пока nil.
    func image(for name: String, kind: ChatAttachment.Kind) -> UIImage? {
        if let image = images[name] { return image }
        guard let files, kind == .image || kind == .video, !inFlight.contains(name) else { return nil }
        inFlight.insert(name)
        // Файл миниатюры.
        let url = files.url(for: name)
        Task.detached(priority: .utility) {
            let image = kind == .image ? Self.photoThumbnail(url) : await Self.videoFrame(url)
            await MainActor.run {
                self.inFlight.remove(name)
                if let image { self.images[name] = image }
            }
        }
        return nil
    }

    /// Уменьшенное фото без чтения целиком.
    nonisolated static func photoThumbnail(_ url: URL) -> UIImage? {
        guard let source = CGImageSourceCreateWithURL(url as CFURL, nil) else { return nil }
        // Параметры миниатюры: с поворотом EXIF, не больше `maxPixels`.
        let options: [CFString: Any] = [kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceCreateThumbnailWithTransform: true,
                                        kCGImageSourceThumbnailMaxPixelSize: maxPixels]
        guard let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary) else { return nil }
        return UIImage(cgImage: image)
    }

    /// Первый кадр видео.
    nonisolated static func videoFrame(_ url: URL) async -> UIImage? {
        let generator = AVAssetImageGenerator(asset: AVURLAsset(url: url))
        generator.appliesPreferredTrackTransform = true
        generator.maximumSize = CGSize(width: maxPixels, height: maxPixels)
        guard let frame = try? await generator.image(at: .zero).image else { return nil }
        return UIImage(cgImage: frame)
    }
}
