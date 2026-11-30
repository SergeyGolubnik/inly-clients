//
//  CallOwnVideoTile.swift
//  Inly · Звонок · Вью
//
//  Что делает: своё превью в углу экрана звонка (PiP) с «Сменить камеру», пока моя камера включена; стоит над
//  кнопками звонка — шапка и баннеры (перевод, баланс) сверху остаются видны.
//  Зачем: план 2026-10-17-video-calls (Ф5): себя видно в углу, как в мессенджерах.
//  Связи: CallScreen, CallViewModel+Video; кит: InlyVideoTile.
//

import SwiftUI

/// Своё превью в углу звонка.
struct CallOwnVideoTile: View {
    /// Модель экрана звонка (значения и намерения).
    let viewModel: CallViewModel

    /// Превью, пока камера включена.
    var body: some View {
        if viewModel.showsOwnPreview {
            InlyVideoTile(mirrored: viewModel.mirrorsOwnPreview, flipLabel: L10n.Call.videoFlipCamera, onFlip: viewModel.switchCamera,
                          onAttach: viewModel.attachOwnVideo, onDetach: viewModel.detachOwnVideo)
                .padding(.bottom, InlySpacing.s)
        }
    }
}

#if DEBUG
#Preview("Звонок: своё превью") {
    // Контейнер превью (камера выключена — превью скрыто).
    let container = AppContainer.preview()
    CallOwnVideoTile(viewModel: CallViewModel(container: container))
        .inlyPreviewCanvas()
}
#endif
