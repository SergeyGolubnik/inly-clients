//
//  ChatAttachmentPresentation.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: всё, что экран чата показывает поверх себя ради вложений (меню «скрепки» — в композере):
//  галерея (до 10 фото и видео), камера, выбор документа, лист «Отправить», просмотр на весь экран, «Готовлю…».
//  Зачем: Ф9b — экран чата остаётся композицией (ADR-0009), листы вложений — одним модификатором.
//  Связи: ContactChatViewModel(+Attachments), AttachmentSendSheet, AttachmentViewerScreen, InlyCameraPicker, InlyDocumentPicker.
//

import PhotosUI
import SwiftUI

/// Листы и меню вложений экрана чата.
struct ChatAttachmentPresentation: ViewModifier {
    /// Модель экрана.
    @Bindable var viewModel: ContactChatViewModel

    /// Меню, выбор, отправка и просмотр.
    func body(content: Content) -> some View {
        content
            .photosPicker(isPresented: $viewModel.photoPickerShown, selection: $viewModel.photoSelection, maxSelectionCount: 10,
                          matching: .any(of: [.images, .videos]))
            .onChange(of: viewModel.photoSelection) { _, items in
                if !items.isEmpty { Task { await viewModel.loadPicked() } }
            }
            .fullScreenCover(isPresented: $viewModel.cameraShown) {
                InlyCameraPicker(onImage: viewModel.cameraCaptured(image:), onVideo: viewModel.cameraCaptured(videoURL:)) {
                    viewModel.cameraShown = false
                }
                .ignoresSafeArea()
            }
            // Не `.fileImporter`: копия файла и лист вне перерисовок SwiftUI (ERR-0244).
            .inlyDocumentPicker(isPresented: $viewModel.documentPickerShown, types: [.item], onPick: viewModel.documentPicked)
            .sheet(item: $viewModel.pendingAttachment) { pending in
                AttachmentSendSheet(pending: pending, onSend: viewModel.sendPending(caption:hd:), onCancel: viewModel.cancelPending)
                    .interactiveDismissDisabled()
            }
            .fullScreenCover(item: $viewModel.viewer) { target in
                AttachmentViewerScreen(target: target) { viewModel.viewer = nil }
            }
            .overlay {
                if viewModel.isPreparing {
                    ProgressView()
                        .padding(InlySpacing.l)
                        .background(InlyColor.surfaceCard, in: RoundedRectangle(cornerRadius: InlyRadius.card))
                }
            }
    }
}

/// Вложения на экране чата.
extension View {
    /// Меню «скрепки», выбор, лист «Отправить» и просмотр.
    func chatAttachments(_ viewModel: ContactChatViewModel) -> some View {
        modifier(ChatAttachmentPresentation(viewModel: viewModel))
    }
}
