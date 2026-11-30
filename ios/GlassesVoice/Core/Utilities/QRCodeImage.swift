//
//  QRCodeImage.swift
//  Inly · Ядро · Утилиты
//
//  Что делает: QR-код строки (ссылки `https://inly.chat/c/<код>`) как картинка без размытия: `CIQRCodeGenerator`
//  с коррекцией M, увеличенный целым множителем.
//  Зачем: «Мой QR» и экран «Ждём собеседника…» показывают ссылку QR-кодом — собеседник наводит камеру через стол
//  (план «Общение» §5, сценарии 2 и 4); генератор без сети и без зависимостей.
//  Связи: InlyQRCode (кит), QRCodeImageTests.
//

import CoreImage
import CoreImage.CIFilterBuiltins
import UIKit

/// Генератор QR-кодов.
enum QRCodeImage {
    /// Общий контекст Core Image (создавать на каждый код дорого).
    private static let context = CIContext()

    /// QR-код `text` со стороной не меньше `side` точек (масштаб экрана учитывается); пустой текст — `nil`.
    static func make(_ text: String, side: CGFloat, scale: CGFloat = 3) -> UIImage? {
        guard !text.isEmpty else { return nil }
        // Фильтр генератора: данные и уровень коррекции.
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(text.utf8)
        filter.correctionLevel = "M"
        guard let output = filter.outputImage, output.extent.width > 0 else { return nil }
        // Целый множитель модулей: без интерполяции края остаются чёткими.
        let factor = max(1, (side * scale / output.extent.width).rounded(.up))
        let scaled = output.transformed(by: CGAffineTransform(scaleX: factor, y: factor))
        guard let cgImage = context.createCGImage(scaled, from: scaled.extent) else { return nil }
        return UIImage(cgImage: cgImage, scale: scale, orientation: .up)
    }
}
