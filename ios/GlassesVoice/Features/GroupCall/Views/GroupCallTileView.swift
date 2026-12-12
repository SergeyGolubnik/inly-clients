//
//  GroupCallTileView.swift
//  Inly · Групповой звонок · Подвью
//
//  Что делает: плитка участника группового звонка — видео (GroupCallVideoView), а без камеры круг с инициалами и имя;
//  имя поверх видео; говорит — рамка акцентного цвета; микрофон выключен — значок `micSlash`; ключ кадров не пришёл —
//  «Подключается…».
//  Зачем: у шести участников одновременно (ADR-078 п.8) каждая плитка обязана сказать, кто это и слышно ли его, не
//  открывая карточку.
//  Связи: GroupCallViewModel.Tile (значения), GroupCallVideoView (готовая плитка видео), GroupCallManager (дорожки);
//  GroupCallGrid.
//

import SwiftUI

/// Плитка участника группового звонка.
struct GroupCallTileView: View {
    /// Менеджер звонка: у него берутся видеодорожки.
    let manager: GroupCallManager
    /// Плитка: я или участник.
    let tile: GroupCallViewModel.Tile

    /// Видео или круг с инициалами, значки поверх.
    var body: some View {
        ZStack {
            if tile.video {
                GroupCallVideoView(manager: manager, identity: tile.identity)
            } else {
                face
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(InlyColor.surfaceCard)
        .clipShape(RoundedRectangle(cornerRadius: InlyRadius.card, style: .continuous))
        .overlay { speakingFrame }
        .overlay(alignment: .bottomLeading) { nameOverVideo }
        .overlay(alignment: .topTrailing) { micBadge }
        .overlay(alignment: .bottomTrailing) { connectingBadge }
    }

    /// Круг с инициалами и имя под ним (камера выключена).
    private var face: some View {
        VStack(spacing: InlySpacing.s) {
            InlyAvatar(initials: tile.initials, size: InlySize.avatarLarge)
            Text(tile.name)
                .inlyFont(.subheadline)
                .foregroundStyle(InlyColor.textPrimary)
                .lineLimit(1)
        }
        .padding(InlySpacing.s)
    }

    /// Имя поверх видео: лица не всегда узнаются.
    @ViewBuilder
    private var nameOverVideo: some View {
        if tile.video {
            Text(tile.name)
                .inlyFont(.footnote)
                .foregroundStyle(InlyColor.textPrimary)
                .lineLimit(1)
                .padding(InlySpacing.s)
        }
    }

    /// Микрофон выключен — значок в углу.
    @ViewBuilder
    private var micBadge: some View {
        if !tile.micOn {
            Image(sova: InlySymbol.micSlash)
                .inlyFont(.footnote)
                .foregroundStyle(InlyColor.textPrimary)
                .padding(InlySpacing.s)
        }
    }

    /// Ключ кадров участника ещё не пришёл: его видео и звук расшифруются через миг.
    @ViewBuilder
    private var connectingBadge: some View {
        if !tile.secured {
            Text(L10n.GroupCall.connectingMember)
                .inlyFont(.caption)
                .foregroundStyle(InlyColor.textSecondary)
                .lineLimit(1)
                .padding(InlySpacing.s)
        }
    }

    /// Рамка говорящего: акцентный цвет и скругление плитки; молчит — рамки нет.
    @ViewBuilder
    private var speakingFrame: some View {
        if tile.speaking {
            RoundedRectangle(cornerRadius: InlyRadius.card, style: .continuous)
                .stroke(InlyColor.accent, lineWidth: InlySize.selectionStroke)
        }
    }
}

#if DEBUG
#Preview("Групповой звонок: плитка") {
    let container = AppContainer.preview()
    HStack(spacing: InlySpacing.s) {
        GroupCallTileView(manager: container.groupCalls.manager,
                          tile: GroupCallViewModel.Tile(id: "me", identity: nil, name: String("Вы"), initials: String("В"),
                                                        video: false, speaking: false, micOn: true, secured: true))
        GroupCallTileView(manager: container.groupCalls.manager,
                          tile: GroupCallViewModel.Tile(id: "b:1", identity: "b:1", name: String("Боб"), initials: String("Б"),
                                                        video: false, speaking: true, micOn: false, secured: false))
    }
    .frame(height: InlySize.avatarLarge)
    .inlyPreviewCanvas()
    .preferredColorScheme(.dark)
}
#endif
