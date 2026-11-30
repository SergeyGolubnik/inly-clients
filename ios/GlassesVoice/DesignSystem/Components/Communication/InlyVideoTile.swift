//
//  InlyVideoTile.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: своя камера в углу видеозвонка (PiP) — `InlyVideoSurface` 104 × 140 pt со скруглением, зеркало для
//  фронтальной камеры и круглая кнопка «Сменить камеру» в нижнем углу (касание ≥ 44 pt, подпись для VoiceOver).
//  Зачем: план 2026-10-17-video-calls (Ф5): как в мессенджерах — собеседник на весь экран, себя видно в углу.
//  Связи: InlyVideoSurface, CallVideoBackdrop; `InlySize.videoTile*`, `InlyRadius.cardCompact`, `InlyColor.onVideo`.
//

import SwiftUI

/// Своя камера в углу видеозвонка.
struct InlyVideoTile: View {
    /// Зеркалить (фронтальная камера).
    let mirrored: Bool
    /// Подпись кнопки «Сменить камеру» для VoiceOver.
    let flipLabel: String
    /// «Сменить камеру».
    let onFlip: () -> Void
    /// Вью создана — подключить к своей камере.
    let onAttach: (UIView) -> Void
    /// Вью уходит — отключить.
    let onDetach: (UIView) -> Void

    /// Превью со скруглением и кнопкой.
    var body: some View {
        InlyVideoSurface(fills: true, mirrored: mirrored, onAttach: onAttach, onDetach: onDetach)
            .frame(width: InlySize.videoTileWidth, height: InlySize.videoTileHeight)
            .clipShape(RoundedRectangle(cornerRadius: InlyRadius.cardCompact, style: .continuous))
            .overlay(alignment: .bottomTrailing) {
                Button(action: onFlip) {
                    Image(sova: InlySymbol.cameraFlip)
                        .inlyFont(.callout)
                        .foregroundStyle(InlyColor.onVideo)
                        .frame(width: InlySize.minTapHeight, height: InlySize.minTapHeight)
                        .background(InlyColor.mediaScrim, in: Circle())
                }
                .buttonStyle(.plain)
                .padding(InlySpacing.xs)
                .accessibilityLabel(flipLabel)
            }
    }
}

#if DEBUG
#Preview("Своя камера в углу") {
    InlyVideoTile(mirrored: true, flipLabel: String("Flip camera"), onFlip: {}, onAttach: { _ in }, onDetach: { _ in })
        .inlyPreviewCanvas()
}
#endif
