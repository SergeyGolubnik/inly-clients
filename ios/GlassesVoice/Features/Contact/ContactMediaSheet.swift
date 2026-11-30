//
//  ContactMediaSheet.swift
//  Inly · Контакт
//
//  Что делает: лист «Медиа и файлы»: сетка фото и видео (видео — значок «▶»), ниже — документы и голосовые; пусто —
//  подсказка; касание — просмотр на весь экран.
//  Зачем: Ф9b — «Медиа, ссылки и файлы» в «Инфо» контакта, как в WhatsApp.
//  Связи: ContactMediaViewModel, InlySheetScaffold, InlyAttachmentView, AttachmentViewerScreen, ContactDetailSheet.
//

import SwiftUI

/// Лист «Медиа и файлы».
struct ContactMediaSheet: View {
    /// Модель листа.
    @State private var viewModel: ContactMediaViewModel
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// Лист поверх готовой модели.
    init(viewModel: ContactMediaViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Сетка, список или подсказка.
    var body: some View {
        InlySheetScaffold(title: L10n.Contact.mediaTitle, spacing: InlySpacing.l, closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            if viewModel.isEmpty {
                InlyHintText(text: L10n.Contact.mediaEmpty, alignment: .center)
            }
            if !viewModel.media.isEmpty {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: InlySize.mediaGridCell), spacing: InlySpacing.xxs)], spacing: InlySpacing.xxs) {
                    ForEach(viewModel.media) { item in
                        cell(item)
                    }
                }
            }
            ForEach(viewModel.documents) { item in
                InlyAttachmentView(model: item.model, onTap: { viewModel.open(item) })
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .fullScreenCover(item: $viewModel.viewer) { target in
            AttachmentViewerScreen(target: target) { viewModel.viewer = nil }
        }
    }

    /// Клетка сетки: миниатюра, у видео — «▶».
    private func cell(_ item: ContactMediaItem) -> some View {
        Button { viewModel.open(item) } label: {
            ZStack {
                if let image = item.model.thumbnail {
                    Image(uiImage: image).resizable().scaledToFill()
                } else {
                    InlyColor.surfaceCardStroke
                }
                if item.kind == .video {
                    Image(sova: InlySymbol.playVideo).inlyFont(.headline).foregroundStyle(InlyColor.swipeForeground)
                }
            }
            .frame(minWidth: InlySize.mediaGridCell, minHeight: InlySize.mediaGridCell)
            .aspectRatio(1, contentMode: .fill)
            .clipped()
        }
        .buttonStyle(.plain)
        .accessibilityLabel(item.model.title ?? "")
    }
}

#if DEBUG
#Preview("Медиа и файлы") {
    // Контейнер превью.
    let container = AppContainer.preview()
    ContactMediaSheet(viewModel: ContactMediaViewModel(container: container, contactID: CommunicationPreviewData.anna.id))
}
#endif
