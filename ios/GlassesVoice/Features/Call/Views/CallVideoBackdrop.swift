//
//  CallVideoBackdrop.swift
//  Inly · Звонок · Вью
//
//  Что делает: фон экрана звонка — обычный фон, а когда идут кадры собеседника, его видео на весь экран с затемнением
//  сверху и снизу (своё превью в углу — CallOwnVideoTile).
//  Зачем: план 2026-10-17-video-calls (Ф5): видео как в мессенджерах — собеседник на весь экран, себя видно в углу,
//  шапка, субтитры и кнопки звонка остаются поверх.
//  Связи: CallScreen, CallViewModel+Video, CallOwnVideoTile; кит: InlyVideoSurface.
//

import SwiftUI

/// Фон звонка с видео собеседника.
struct CallVideoBackdrop: View {
    /// Модель экрана звонка (значения и намерения).
    let viewModel: CallViewModel

    /// Видео собеседника или обычный фон.
    var body: some View {
        ZStack {
            InlyColor.screenBackground
            if viewModel.showsPeerVideo {
                InlyVideoSurface(fills: true, scrim: true, onAttach: viewModel.attachPeerVideo, onDetach: viewModel.detachPeerVideo)
            }
        }
        .ignoresSafeArea()
    }
}

#if DEBUG
#Preview("Звонок: фон без видео") {
    // Контейнер превью (видео нет — обычный фон).
    let container = AppContainer.preview()
    CallVideoBackdrop(viewModel: CallViewModel(container: container))
}
#endif
