//
//  CallActiveView.swift
//  Inly · Звонок · Подвью
//
//  Что делает: разговор — баннер перевода («С переводом · ru ↔ es» с переключателем «Озвучка» или «Без перевода ·
//  Перезвонить с переводом»), подсказка «Говорите по очереди», предупреждение сервера, «Связь восстанавливается…»,
//  субтитры обеих сторон (поверх видео собеседника — внизу на затемнении) и панель «Звук выкл.» / «Звук» (телефон у
//  уха, динамик, гарнитуры — фаза 5) / «Видео» / «Завершить».
//  Зачем: план «Общение» §5 сценарии 2, 5, 6, 7; план finish-2.1, 7.2 (субтитры в видео обязательно, перевод голосом —
//  отдельным переключателем, владелец 17.10); статусы дублируются текстом (доступность).
//  Связи: CallViewModel (значения и намерения), InlyCallStatusBanner, CallSubtitlesView, InlyCallControlBar, CallScreen.
//

import SwiftUI

/// Идущий звонок.
struct CallActiveView: View {
    /// Модель экрана звонка (значения и намерения).
    let viewModel: CallViewModel

    /// Баннеры, субтитры, панель.
    var body: some View {
        VStack(spacing: InlySpacing.m) {
            if viewModel.stage == .reconnecting {
                InlyCallStatusBanner(symbol: InlySymbol.reconnecting, message: L10n.Call.stateReconnecting, tone: .warning)
            }
            if viewModel.isOnHold {
                InlyCallStatusBanner(symbol: InlySymbol.callOnHold, message: L10n.Call.stateOnHold, tone: .warning,
                                     actionTitle: L10n.Call.holdResume) { viewModel.resumeFromHold() }
            }
            if let warning = viewModel.warningText {
                InlyCallStatusBanner(symbol: InlySymbol.lowBalance, message: warning, tone: .warning)
            }
            if viewModel.showsCameraDenied {
                InlyCallStatusBanner(symbol: InlySymbol.camera, message: L10n.Call.videoCameraDenied, tone: .warning,
                                     actionTitle: L10n.Call.videoOpenSettings) { viewModel.openCameraSettings() }
            }
            if let hint = viewModel.videoHint { InlyHintText(text: hint, alignment: .center) }
            CallSubtitlesView(lines: viewModel.subtitles, speaker: viewModel.speakerName, isRightToLeft: viewModel.isRightToLeft,
                              overVideo: viewModel.showsPeerVideo, leavesRoomForPreview: viewModel.showsOwnPreview)
                // Своё превью видео — в углу над кнопками (план 2026-10-17-video-calls).
                .overlay(alignment: .bottomTrailing) { CallOwnVideoTile(viewModel: viewModel) }
            InlyCallControlBar {
                InlyCallControlButton(symbol: viewModel.isMuted ? InlySymbol.micSlash : InlySymbol.micOn, title: L10n.Call.controlMute,
                                      style: viewModel.isMuted ? .on : .normal, action: viewModel.toggleMute)
                    .accessibilityIdentifier(AccessibilityID.callMute)
                if viewModel.canChat {
                    InlyCallControlButton(symbol: InlySymbol.message, title: viewModel.chatUnread > 0 ? L10n.Call.controlChatUnread(viewModel.chatUnread)
                                          : L10n.Call.controlChat, style: viewModel.chatUnread > 0 ? .on : .normal, action: viewModel.openChat)
                }
                InlyAudioRouteButton(title: L10n.Call.controlAudio, menuTitle: L10n.Call.routeMenuTitle,
                                     items: viewModel.audioRouteItems, onSelect: viewModel.selectAudioRoute)
                    .accessibilityIdentifier(AccessibilityID.callAudioRoute)
                if viewModel.showsVideoButton {
                    InlyCallControlButton(symbol: viewModel.isCameraOn ? InlySymbol.video : InlySymbol.videoSlash, title: L10n.Call.controlVideo,
                                          style: viewModel.isCameraOn ? .on : .normal, action: viewModel.toggleCamera)
                        .accessibilityIdentifier(AccessibilityID.callVideo)
                }
                InlyCallControlButton(symbol: InlySymbol.phoneDown, title: L10n.Call.controlEnd, style: .end, action: viewModel.hangUp)
                    .accessibilityIdentifier(AccessibilityID.callHangUp)
            }
        }
    }
}

#if DEBUG
#Preview("Звонок: идёт") {
    // Контейнер превью.
    let container = AppContainer.preview()
    CallActiveView(viewModel: CallViewModel(container: container))
        .inlyPreviewCanvas()
}
#endif
