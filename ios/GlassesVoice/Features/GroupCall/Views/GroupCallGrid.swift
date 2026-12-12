//
//  GroupCallGrid.swift
//  Inly · Групповой звонок · Подвью
//
//  Что делает: сетка плиток группового звонка (C-0071) — 1–2 плитки столбцом, 3–4 в 2×2, 5–6 в 2×3; плитки делят
//  высоту экрана поровну (до шести человек видны одновременно, ADR-078 п.8).
//  Зачем: раскладка — одно правило по числу колонок, а не шесть веток по числу людей; экран звонка занят видео,
//  прокрутки нет.
//  Связи: GroupCallViewModel.Tile и `columns`, GroupCallTileView, GroupCallScreen.
//

import SwiftUI

/// Сетка плиток группового звонка.
struct GroupCallGrid: View {
    /// Менеджер звонка: видеодорожки плиток.
    let manager: GroupCallManager
    /// Плитки: я первым.
    let tiles: [GroupCallViewModel.Tile]
    /// Колонок в сетке (1 или 2).
    let columns: Int

    /// Плитки в сетке на всю доступную высоту.
    var body: some View {
        GeometryReader { proxy in
            // Ряды, промежутки и высота плитки — из доступной высоты, чтобы сетка заполнила экран.
            let rows = max(1, (tiles.count + columns - 1) / max(columns, 1))
            let gap = InlySpacing.s
            let height = max(0, (proxy.size.height - gap * CGFloat(rows - 1)) / CGFloat(rows))
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: gap), count: max(columns, 1)), spacing: gap) {
                ForEach(tiles) { tile in
                    GroupCallTileView(manager: manager, tile: tile)
                        .frame(height: height)
                }
            }
        }
    }
}

#if DEBUG
#Preview("Групповой звонок: сетка") {
    let container = AppContainer.preview()
    let tiles = (0..<4).map { index in
        GroupCallViewModel.Tile(id: "m\(index):1", identity: "m\(index):1", name: String("Участник \(index)"),
                                initials: String("У"), video: false, speaking: index == 1, micOn: index != 2, secured: true)
    }
    GroupCallGrid(manager: container.groupCalls.manager, tiles: tiles, columns: 2)
        .padding(InlySpacing.l)
        .inlyPreviewCanvas()
        .preferredColorScheme(.dark)
}
#endif
