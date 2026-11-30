//
//  QRScannerPreview.swift
//  Inly · Приглашение · Подвью
//
//  Что делает: живая картинка камеры сканера (`AVCaptureVideoPreviewLayer` на сессии `QRScanner`) во всю ширину,
//  заполнение без полос.
//  Зачем: «Сканировать» показывает, куда навести камеру (план §5 сценарий 4).
//  Связи: QRScanner, InviteScanView.
//

import AVFoundation
import SwiftUI
import UIKit

/// Превью камеры сканера.
struct QRScannerPreview: UIViewRepresentable {
    /// Сессия камеры.
    let session: AVCaptureSession

    /// Вью со слоем превью.
    func makeUIView(context: Context) -> PreviewView {
        // Вью превью на сессии.
        let view = PreviewView()
        view.previewLayer.session = session
        view.previewLayer.videoGravity = .resizeAspectFill
        return view
    }

    /// Сессия не меняется.
    func updateUIView(_ view: PreviewView, context: Context) {}

    /// Вью, чей слой — превью камеры.
    final class PreviewView: UIView {
        /// Класс слоя — превью камеры.
        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        /// Слой превью.
        var previewLayer: AVCaptureVideoPreviewLayer {
            // Слой этого класса задан `layerClass`.
            guard let layer = layer as? AVCaptureVideoPreviewLayer else { fatalError("layerClass") }
            return layer
        }
    }
}

#if DEBUG
#Preview("Камера сканера") {
    QRScannerPreview(session: AVCaptureSession())
        .frame(height: InlySize.qrScanner)
}
#endif
