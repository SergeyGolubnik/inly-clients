//
//  GroupCallVideoView.swift
//  Inly · Групповой звонок · Подвью
//
//  Что делает: видео участника группового звонка — дорожка камеры из комнаты LiveKit (`identity == nil` — моя, зеркально);
//  нет дорожки — пусто (плитка рисует инициалы под ним).
//  Зачем: экран звонка (C-0071 Ф6) не знает о LiveKit; дорожка берётся у менеджера при каждой перерисовке (менеджер
//  @Observable — плитка обновляется, когда участник включил камеру).
//  Связи: GroupCallManager (`videoTrack`), экран группового звонка (плитки сетки).
//

import LiveKit
import SwiftUI

/// Видео участника группового звонка.
struct GroupCallVideoView: View {
    /// Менеджер звонка.
    let manager: GroupCallManager
    /// Полная identity участника в LiveKit, nil для моего видео.
    let identity: String?

    /// Дорожка камеры или пусто.
    var body: some View {
        if let track = manager.videoTrack(identity: identity) {
            SwiftUIVideoView(track, layoutMode: .fill, mirrorMode: identity == nil ? .mirror : .off)
        } else {
            Color.clear
        }
    }
}

#if DEBUG
/// Превью: без звонка — пусто.
#Preview {
    GroupCallVideoView(manager: GroupCallManager(backend: BackendGroupCalls(client: { nil }), keys: GroupCallKeyChannel()), identity: nil)
}
#endif
