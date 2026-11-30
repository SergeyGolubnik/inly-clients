//
//  QRScanner.swift
//  Inly · Сервисы / Камера
//
//  Что делает: сканер QR задней камерой iPhone (`AVCaptureMetadataOutput`): разрешение камеры, запуск и остановка
//  сессии вне главного потока, фонарик; каждый распознанный текст — в `onCode` (повтор того же текста не шлётся).
//  Зачем: «Добавить контакт» → «Сканировать» (план «Общение» §5 сценарий 4); камера очков и снимки ассистента здесь не
//  участвуют — отдельная сессия только на время листа.
//  Связи: QRScannerPreview (слой превью), InviteViewModel (`onCode`), Info.plist NSCameraUsageDescription.
//

import AVFoundation
import Foundation

/// Сканер QR-кодов.
@MainActor
final class QRScanner: NSObject {
    /// Состояние доступа к камере.
    enum Access: Equatable {
        /// Ещё не спрашивали или спрашиваем.
        case unknown
        /// Разрешено, сессия готова.
        case granted
        /// Запрещено (или камеры нет) — только ручной ввод.
        case denied
    }

    /// Сессия камеры (слой превью показывает её).
    let session = AVCaptureSession()
    /// Распознанный текст (главный поток).
    var onCode: (String) -> Void = { _ in }
    /// Последний отправленный текст — тот же код подряд не шлётся.
    private var lastCode: String?
    /// Сессия настроена.
    private var configured = false
    /// Очередь сессии (старт и стоп блокируют поток).
    private let queue = DispatchQueue(label: "com.sova.qrscanner")

    /// Спрашивает разрешение (если нужно) и настраивает сессию; итог — доступ.
    func prepare() async -> Access {
        // Разрешение камеры.
        var status = AVCaptureDevice.authorizationStatus(for: .video)
        if status == .notDetermined {
            status = await AVCaptureDevice.requestAccess(for: .video) ? .authorized : .denied
        }
        guard status == .authorized else { return .denied }
        return configure() ? .granted : .denied
    }

    /// Вход камеры и выход метаданных QR.
    private func configure() -> Bool {
        if configured { return true }
        guard let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back),
              let input = try? AVCaptureDeviceInput(device: device), session.canAddInput(input) else { return false }
        // Выход распознавания кодов.
        let output = AVCaptureMetadataOutput()
        session.beginConfiguration()
        session.addInput(input)
        guard session.canAddOutput(output) else {
            session.commitConfiguration()
            return false
        }
        session.addOutput(output)
        output.setMetadataObjectsDelegate(self, queue: .main)
        output.metadataObjectTypes = [.qr]
        session.commitConfiguration()
        configured = true
        return true
    }

    /// Запускает камеру.
    func start() {
        lastCode = nil
        let session = session
        queue.async { if !session.isRunning { session.startRunning() } }
    }

    /// Останавливает камеру (лист закрыт или вкладка «Мой QR»).
    func stop() {
        let session = session
        queue.async { if session.isRunning { session.stopRunning() } }
        setTorch(false)
    }

    /// Включает или выключает фонарик (если он есть).
    func setTorch(_ on: Bool) {
        guard let device = AVCaptureDevice.default(for: .video), device.hasTorch, (try? device.lockForConfiguration()) != nil else { return }
        device.torchMode = on ? .on : .off
        device.unlockForConfiguration()
    }
}

/// Распознанные коды камеры.
extension QRScanner: AVCaptureMetadataOutputObjectsDelegate {
    /// Камера нашла коды (очередь `.main`, заданная в `configure`).
    nonisolated func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput metadataObjects: [AVMetadataObject],
                                    from connection: AVCaptureConnection) {
        // Текст первого QR в кадре.
        guard let text = (metadataObjects.first as? AVMetadataMachineReadableCodeObject)?.stringValue else { return }
        MainActor.assumeIsolated {
            guard text != lastCode else { return }
            lastCode = text
            onCode(text)
        }
    }
}
