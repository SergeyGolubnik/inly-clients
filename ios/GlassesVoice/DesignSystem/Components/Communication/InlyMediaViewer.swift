//
//  InlyMediaViewer.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: полноэкранный просмотр вложения: фото — с увеличением щипком и двойным касанием, видео — системный
//  плеер; сверху — «Закрыть» и «Поделиться» (в листе — «Сохранить изображение / видео»).
//  Зачем: Ф9b — «просмотр и сохранить» как в WhatsApp: сохраняет системный лист, своего кода записи в Фото нет; пункт
//  «Сохранить изображение / видео» лист показывает только при `NSPhotoLibraryAddUsageDescription` в plist (16.10, п. 5.5).
//  Связи: AttachmentViewerScreen (экран), InlySymbol, InlyColor.
//

import AVKit
import SwiftUI

/// Просмотр фото или видео.
struct InlyMediaViewer: View {
    /// Фото; nil — видео.
    var image: UIImage?
    /// Файл видео; nil — фото.
    var videoURL: URL?
    /// Файл для «Поделиться».
    let shareURL: URL
    /// Подпись «Закрыть».
    let closeLabel: String
    /// Закрыть.
    let onClose: () -> Void

    /// Увеличение фото.
    @State private var scale: CGFloat = 1
    /// Увеличение в начале щипка.
    @State private var baseScale: CGFloat = 1
    /// Плеер видео (создаётся при появлении).
    @State private var player: AVPlayer?

    /// Медиа на чёрном фоне и панель сверху.
    var body: some View {
        ZStack {
            InlyColor.mediaBackground.ignoresSafeArea()
            if let image {
                Image(uiImage: image)
                    .resizable()
                    .scaledToFit()
                    .scaleEffect(scale)
                    .gesture(
                        MagnifyGesture()
                            .onChanged { value in scale = max(1, min(5, baseScale * value.magnification)) }
                            .onEnded { _ in baseScale = scale }
                    )
                    .onTapGesture(count: 2) {
                        withAnimation(.easeOut(duration: 0.2)) { scale = scale > 1 ? 1 : 2.5 }
                        baseScale = scale
                    }
            } else if let player {
                VideoPlayer(player: player)
            }
        }
        .overlay(alignment: .top) {
            HStack {
                Button(closeLabel, action: onClose).buttonStyle(.inlyQuiet)
                Spacer()
                ShareLink(item: shareURL) { Image(sova: InlySymbol.share).inlyFont(.headline) }
                    .tint(InlyColor.swipeForeground)
            }
            .padding(.horizontal, InlySpacing.screen)
            .padding(.vertical, InlySpacing.s)
            .background(InlyColor.mediaScrim)
        }
        // Не preferredColorScheme: открытый из листа просмотр оставлял бы сам лист тёмным (ERR-0374).
        .environment(\.colorScheme, .dark)
        .statusBarHidden()
        .onAppear {
            guard let videoURL, player == nil else { return }
            let player = AVPlayer(url: videoURL)
            self.player = player
            player.play()
        }
        .onDisappear { player?.pause() }
    }
}

#if DEBUG
#Preview("Просмотр фото") {
    InlyMediaViewer(image: UIImage(systemName: "photo"), shareURL: URL(fileURLWithPath: "/tmp/photo.jpg"), closeLabel: String("Close")) {}
}
#endif
