//
//  InlyCameraPicker.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: системная камера для вложения: фото или видео (до 3 минут); снятое — изображением или файлом видео.
//  Зачем: Ф9b — «Камера» в меню «скрепки», как в WhatsApp; доступ к камере и микрофону уже описан в Info.plist.
//  Связи: ContactChatScreen (лист камеры), ContactChatViewModel+Attachments.
//

import SwiftUI
import UniformTypeIdentifiers

/// Системная камера.
struct InlyCameraPicker: UIViewControllerRepresentable {
    /// Снято фото.
    let onImage: (UIImage) -> Void
    /// Снято видео (временный файл).
    let onVideo: (URL) -> Void
    /// Закрыть без снимка.
    let onCancel: () -> Void

    /// Камера с фото и видео.
    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = UIImagePickerController.isSourceTypeAvailable(.camera) ? .camera : .photoLibrary
        picker.mediaTypes = [UTType.image.identifier, UTType.movie.identifier]
        picker.videoMaximumDuration = 180
        picker.videoQuality = .typeHigh
        picker.delegate = context.coordinator
        return picker
    }

    /// Обновлять нечего.
    func updateUIViewController(_ picker: UIImagePickerController, context: Context) {}

    /// Делегат камеры.
    func makeCoordinator() -> Coordinator { Coordinator(parent: self) }

    /// Делегат: фото, видео или отмена.
    final class Coordinator: NSObject, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
        /// Обёртка с замыканиями.
        let parent: InlyCameraPicker

        /// Делегат над обёрткой.
        init(parent: InlyCameraPicker) {
            self.parent = parent
        }

        /// Снято: фото или видео.
        func imagePickerController(_ picker: UIImagePickerController, didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
            if let url = info[.mediaURL] as? URL {
                parent.onVideo(url)
            } else if let image = info[.originalImage] as? UIImage {
                parent.onImage(image)
            } else {
                parent.onCancel()
            }
        }

        /// Отмена.
        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            parent.onCancel()
        }
    }
}

#if DEBUG
#Preview("Камера") {
    InlyCameraPicker(onImage: { _ in }, onVideo: { _ in }, onCancel: {})
}
#endif
