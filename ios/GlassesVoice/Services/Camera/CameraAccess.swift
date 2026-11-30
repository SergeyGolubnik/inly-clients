//
//  CameraAccess.swift
//  Inly · Сервисы / Камера
//
//  Что делает: доступ к камере перед системной камерой вложений: не спрашивали — системный запрос, разрешено — да,
//  запрещено или ограничено — нет (экран подсказывает «Настройки → Inly» с кнопкой «Открыть настройки»: повторно
//  спросить iOS не даёт — системный запрос показывается приложению один раз); итог — в журнал.
//  Зачем: владелец 16.10 (Debug на Air) — «Камера» в чате не запрашивала разрешения: UIImagePickerController при
//  запрете молча показывает пустую камеру, а сам повторно не спрашивает (ERR-0241).
//  Связи: ContactChatViewModel+Attachments, InlyCameraPicker.
//
import AVFoundation
import UIKit

/// Доступ к камере для вложений.
enum CameraAccess {
    /// Можно открыть камеру: спрашивает при первом обращении (журнал — на главном потоке).
    @MainActor
    static func request() async -> Bool {
        let status = AVCaptureDevice.authorizationStatus(for: .video)
        // Ответ: разрешено сейчас или после системного запроса.
        let granted: Bool
        switch status {
        case .authorized: granted = true
        case .notDetermined: granted = await AVCaptureDevice.requestAccess(for: .video)
        default: granted = false
        }
        AppLog.shared.note(.camera, "камера вложения: доступ \(name(of: status)) → \(granted ? "открываю" : "нет, подсказка «Настройки»")")
        return granted
    }

    /// «Открыть настройки»: страница Inly в Настройках iPhone с переключателем «Камера».
    @MainActor
    static func openSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        AppLog.shared.note(.camera, "камера вложения: открываю Настройки")
        UIApplication.shared.open(url)
    }

    /// Состояние доступа идентификатором для журнала.
    private static func name(of status: AVAuthorizationStatus) -> String {
        switch status {
        case .authorized: return "authorized"
        case .notDetermined: return "notDetermined"
        case .denied: return "denied"
        case .restricted: return "restricted"
        @unknown default: return "unknown"
        }
    }
}
