//
//  AttachmentViewerScreen.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: вложение на весь экран: фото и видео — просмотр кита с «Поделиться» (там же «Сохранить»), документ —
//  системный QuickLook.
//  Зачем: Ф9b — «просмотр и сохранить» как в WhatsApp.
//  Связи: AttachmentViewerTarget, InlyMediaViewer, InlyDocumentPreview; ContactChatScreen, ContactMediaScreen.
//

import SwiftUI

/// Просмотр вложения.
struct AttachmentViewerScreen: View {
    /// Что показать.
    let target: AttachmentViewerTarget
    /// Закрыть.
    let onClose: () -> Void

    /// Фото, видео или документ.
    var body: some View {
        switch target.kind {
        case .image:
            InlyMediaViewer(image: target.image, shareURL: target.url, closeLabel: L10n.Common.actionClose, onClose: onClose)
        case .video:
            InlyMediaViewer(videoURL: target.url, shareURL: target.url, closeLabel: L10n.Common.actionClose, onClose: onClose)
        case .file, .voice:
            InlyDocumentPreview(url: target.url, closeLabel: L10n.Common.actionClose, onClose: onClose).ignoresSafeArea()
        }
    }
}

#if DEBUG
#Preview("Просмотр фото") {
    AttachmentViewerScreen(target: AttachmentViewerTarget(id: String("m1"), url: URL(fileURLWithPath: "/tmp/p.jpg"), kind: .image,
                                                          image: UIImage(systemName: "photo"))) {}
}
#endif
