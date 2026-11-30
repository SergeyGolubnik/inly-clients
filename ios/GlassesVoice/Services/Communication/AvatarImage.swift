//
//  AvatarImage.swift
//  Inly · Сервисы / Общение
//
//  Что делает: готовит фото профиля к отправке — квадрат по центру, сторона 512 px, JPEG не больше 200 КБ (качество
//  снижается ступенями, пока не влезет).
//  Зачем: план 2026-10-15-user-avatar — сервер принимает JPEG до `AVATAR_MAX_KB` (по умолчанию 200); фото с камеры —
//  мегабайты, обрезка в круг на экране без отдельного редактора.
//  Связи: AvatarStore (setMyPhoto), AvatarImageTests.
//

import UIKit

/// Подготовка фото профиля.
enum AvatarImage {
    /// Сторона квадрата (px).
    static let side: CGFloat = 512
    /// Предел JPEG (байт) — как `AVATAR_MAX_KB` сервера по умолчанию; последнее слово за сервером (413).
    static let maxBytes = 200 * 1024
    /// Ступени качества JPEG — от лучшего к худшему.
    static let qualities: [CGFloat] = [0.85, 0.7, 0.55, 0.4, 0.25]

    /// JPEG квадрата по центру; nil — пустая картинка или не влезло даже в худшем качестве.
    static func jpeg(from image: UIImage, side: CGFloat = side, maxBytes: Int = maxBytes) -> Data? {
        // Короткая сторона — сторона квадрата исходника.
        let edge = min(image.size.width, image.size.height)
        guard edge > 0 else { return nil }
        // Размер и сдвиг картинки, чтобы её центр лёг в квадрат.
        let scale = side / edge
        let drawSize = CGSize(width: image.size.width * scale, height: image.size.height * scale)
        let origin = CGPoint(x: (side - drawSize.width) / 2, y: (side - drawSize.height) / 2)
        // Отрисовка в 1× без прозрачности (JPEG).
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        let square = UIGraphicsImageRenderer(size: CGSize(width: side, height: side), format: format).image { _ in
            image.draw(in: CGRect(origin: origin, size: drawSize))
        }
        for quality in qualities {
            if let data = square.jpegData(compressionQuality: quality), data.count <= maxBytes { return data }
        }
        return nil
    }
}
