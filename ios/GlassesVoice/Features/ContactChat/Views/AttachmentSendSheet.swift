//
//  AttachmentSendSheet.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: лист «Отправить» вложения: превью первого фото или кадра видео (документ — значок, имя, размер), «+N»
//  при нескольких, «HD-качество» для фото и видео; подпись и «Отправить» — панелью над клавиатурой; «Отменить» — без отправки.
//  Зачем: Ф9b — подпись и качество перед отправкой, как в WhatsApp.
//  Связи: PendingAttachment, ContactChatViewModel+Attachments (sendPending, cancelPending), InlySheetScaffold.
//

import SwiftUI

/// Лист «Отправить».
struct AttachmentSendSheet: View {
    /// Что отправляется.
    let pending: PendingAttachment
    /// Отправить: подпись и «HD».
    let onSend: (String, Bool) -> Void
    /// Отменить.
    let onCancel: () -> Void

    /// Подпись.
    @State private var caption = ""
    /// «HD-качество».
    @State private var hd = false

    /// Превью и «HD»; подпись и «Отправить» — панелью над клавиатурой.
    var body: some View {
        InlySheetScaffold(title: pending.title, spacing: InlySpacing.l, closeTitle: L10n.Common.actionCancel, onClose: onCancel) {
            if let preview = pending.preview {
                Image(uiImage: preview)
                    .resizable()
                    .scaledToFit()
                    .frame(maxHeight: InlySize.qrScanner)
                    .clipShape(RoundedRectangle(cornerRadius: InlyRadius.cardCompact))
                    .frame(maxWidth: .infinity)
                    .accessibilityHidden(true)
            } else {
                InlyAttachmentView(model: InlyAttachmentModel(kind: .file, title: pending.title, detail: pending.detail ?? "", state: .ready))
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            if pending.preview != nil, let more = pending.detail {
                Text(more).inlyFont(.headline).frame(maxWidth: .infinity)
            }
            if pending.allowsHD {
                Toggle(L10n.Chat.attachHd, isOn: $hd).tint(InlyColor.accent)
            }
        } bottomBar: {
            // Панелью каркаса, не `.safeAreaInset` снаружи: иначе клавиатура закрывает подпись и «Отправить» (ERR-0252).
            InlyComposer(text: $caption, prompt: L10n.Chat.attachCaptionPrompt, sendLabel: L10n.Chat.composerSend) { onSend(caption, hd) }
        }
    }
}

#if DEBUG
#Preview("Отправить фото") {
    AttachmentSendSheet(pending: PendingAttachment(sources: [], preview: UIImage(systemName: "photo"), title: String("Photo"),
                                                   detail: String("+2"), allowsHD: true), onSend: { _, _ in }, onCancel: {})
}
#endif
