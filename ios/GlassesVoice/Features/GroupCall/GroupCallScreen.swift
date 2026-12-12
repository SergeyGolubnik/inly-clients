//
//  GroupCallScreen.swift
//  Inly · Групповой звонок · Экран
//
//  Что делает: полноэкранный групповой звонок (C-0071) — сверху название группы и «N участников» (при входе —
//  «Подключение…»), в середине сетка плиток до шести человек, снизу кнопки «Микрофон», «Камера», «Сменить камеру»
//  (при включённой камере), «Динамик» и красная «Выйти»; отказ сервера — текст и «Закрыть» вместо сетки.
//  Зачем: один экран на все групповые звонки — начатый из чата и принятый из уведомления; он живёт в своём окне
//  (CallWindowPresenter), чтобы кнопки были видны поверх листов приложения (ERR-0206), а подписи — на непрозрачном
//  тёмном фоне (ERR-0114).
//  Связи: GroupCallViewModel, GroupCallHeaderView, GroupCallGrid, GroupCallErrorView; кит — InlyCallControlBar,
//  InlyCallControlButton; MainTabView (окно звонка).
//

import SwiftUI

/// Экран группового звонка.
struct GroupCallScreen: View {
    /// Модель экрана (общая с MainTabView — она решает, показан ли экран).
    let viewModel: GroupCallViewModel

    /// Шапка, сетка (или отказ) и панель кнопок.
    var body: some View {
        VStack(spacing: InlySpacing.l) {
            GroupCallHeaderView(title: viewModel.title, subtitle: viewModel.subtitle)
            if let errorText = viewModel.errorText {
                GroupCallErrorView(message: errorText, onClose: viewModel.close)
            } else {
                GroupCallGrid(manager: viewModel.manager, tiles: viewModel.tiles, columns: viewModel.columns)
                controls
            }
        }
        .padding(.horizontal, InlySpacing.screenSide)
        .padding(.vertical, InlySpacing.screenPadding)
        // Кнопки звонка — выше от нижнего края (как у CallScreen: окно не оставляет места под индикатор).
        .padding(.bottom, InlySpacing.bottomControls)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        // Тёмный фон экрана, а не картинка под кнопками: панель и подписи читаются всегда (ERR-0114).
        .background { InlyColor.screenBackground.ignoresSafeArea() }
        .environment(\.colorScheme, .dark)
        .inlyReadableWidth()
    }

    /// Панель: микрофон, камера, смена камеры (при включённой камере), динамик и «Выйти».
    private var controls: some View {
        InlyCallControlBar {
            InlyCallControlButton(symbol: viewModel.micOn ? InlySymbol.micOn : InlySymbol.micSlash, title: L10n.GroupCall.mic,
                                  style: viewModel.micOn ? .on : .normal, action: viewModel.toggleMic)
            InlyCallControlButton(symbol: viewModel.cameraOn ? InlySymbol.video : InlySymbol.videoSlash, title: L10n.GroupCall.camera,
                                  style: viewModel.cameraOn ? .on : .normal, action: viewModel.toggleCamera)
            // Менять камеру можно только когда она включена: иначе менять нечего.
            if viewModel.cameraOn {
                InlyCallControlButton(symbol: InlySymbol.cameraFlip, title: L10n.GroupCall.switchCamera, action: viewModel.switchCamera)
            }
            InlyCallControlButton(symbol: InlySymbol.speaker, title: L10n.GroupCall.speaker,
                                  style: viewModel.speakerOn ? .on : .normal, action: viewModel.toggleSpeaker)
            InlyCallControlButton(symbol: InlySymbol.phoneDown, title: L10n.GroupCall.leave, style: .end, action: viewModel.leave)
        }
    }
}

#if DEBUG
#Preview("Групповой звонок: окно") {
    // Контейнер превью: звонок не начат — шапка с «Без названия» и «1 участник».
    let container = AppContainer.preview()
    GroupCallScreen(viewModel: GroupCallViewModel(container: container))
        .preferredColorScheme(.dark)
}
#endif
