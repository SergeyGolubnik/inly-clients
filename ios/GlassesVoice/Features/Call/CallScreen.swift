//
//  CallScreen.swift
//  Inly · Звонок: экран
//
//  Что делает: полноэкранный звонок поверх любой вкладки — шапка (аватар, имя, статус или таймер) и по стадии:
//  ожидание собеседника по ссылке (QR, «Отправить ссылку ещё раз», «Отменить»), разговор (баннер, субтитры, панель
//  кнопок) или «Звонок завершён» (причина, «Перезвонить», блок, «Закрыть»); входящий без CallKit — «Ответить» /
//  «Отклонить»; «Свернуть» (сверху слева) — звонок уходит в плашку, приложение доступно (фаза 5, 12.10).
//  Зачем: план «Общение» §5 сценарии 2, 5–8 — один экран для ссылки, контакта и «Совы»; таймер обновляется раз в секунду.
//  Связи: CallViewModel, CallHeaderView, CallWaitingView, CallActiveView, CallIncomingView, CallEndedView, InlyShareSheet;
//  MainTabView (слой поверх вкладок, плашка InlyCallMiniBar).
//

import SwiftUI

/// Экран звонка.
struct CallScreen: View {
    /// Модель экрана (общая с MainTabView — она решает, показан ли экран).
    @Bindable var viewModel: CallViewModel
    /// Тема системы (поверх видео собеседника экран всегда тёмный).
    @Environment(\.colorScheme) private var colorScheme

    /// Шапка и содержимое стадии.
    var body: some View {
        VStack(spacing: InlySpacing.xxl) {
            TimelineView(.periodic(from: .now, by: 1)) { context in
                CallHeaderView(name: viewModel.peerName, initials: viewModel.peerInitials, image: viewModel.peerAvatar,
                               status: viewModel.elapsedText(at: context.date) ?? viewModel.statusText, compact: viewModel.showsPeerVideo)
            }
            stageContent
        }
        .padding(.vertical, InlySpacing.screenPadding)
        .padding(.horizontal, InlySpacing.screenSide)
        // Кнопки звонка — выше от нижнего края (владелец 15.10).
        .padding(.bottom, InlySpacing.bottomControls)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .overlay(alignment: .topLeading) { minimizeButton }
        .inlyReadableWidth()
        // Видео собеседника на весь экран (план 2026-10-17-video-calls; своё превью — над кнопками, CallActiveView);
        // поверх видео — тёмная тема.
        .background { CallVideoBackdrop(viewModel: viewModel) }
        .environment(\.colorScheme, viewModel.showsPeerVideo ? .dark : colorScheme)
        .onChange(of: viewModel.linkURL) { _, _ in viewModel.linkAppeared() }
        .onAppear { viewModel.linkAppeared() }
        .sheet(isPresented: $viewModel.showsShareSheet) {
            InlyShareSheet(items: viewModel.shareItems, onComplete: viewModel.shared(channel:))
                .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $viewModel.showsChat) {
            CallChatSheet(viewModel: viewModel.makeChatViewModel())
        }
    }

    /// «Свернуть» — пока звонок идёт (не на входящем и не на экране конца).
    @ViewBuilder
    private var minimizeButton: some View {
        if viewModel.stage != .ended, viewModel.stage != .incoming {
            Button(action: viewModel.minimize) {
                Image(sova: InlySymbol.minimize)
                    .inlyFont(.headline)
                    .foregroundStyle(InlyColor.textPrimary)
                    .frame(width: InlySize.callMiniBar, height: InlySize.callMiniBar)
            }
            .buttonStyle(.plain)
            .padding(.leading, InlySpacing.s)
            .accessibilityLabel(L10n.Call.controlMinimize)
            .accessibilityIdentifier(AccessibilityID.callMinimize)
        }
    }

    /// Содержимое стадии.
    @ViewBuilder
    private var stageContent: some View {
        switch viewModel.stage {
        case .incoming:
            CallIncomingView(onAnswer: { Task { await viewModel.answerIncoming() } }, onDecline: viewModel.declineIncoming,
                             isVideo: viewModel.isIncomingVideo)
        case .connecting, .ringing:
            Spacer()
            ProgressView()
            Spacer()
            InlyCallControlBar {
                InlyCallControlButton(symbol: InlySymbol.phoneDown, title: L10n.Call.controlEnd, style: .end, action: viewModel.hangUp)
                    .accessibilityIdentifier(AccessibilityID.callHangUp)
            }
        case .waitingForGuest:
            CallWaitingView(link: viewModel.linkURL, onShareAgain: viewModel.shareAgain, onCancel: viewModel.hangUp)
        case .active, .reconnecting:
            CallActiveView(viewModel: viewModel)
        case .ended:
            CallEndedView(viewModel: viewModel)
        }
    }
}

#if DEBUG
#Preview("Звонок: соединяемся") {
    // Контейнер превью (звонок не начат — стадия «соединяемся»).
    let container = AppContainer.preview()
    CallScreen(viewModel: CallViewModel(container: container))
}
#endif
