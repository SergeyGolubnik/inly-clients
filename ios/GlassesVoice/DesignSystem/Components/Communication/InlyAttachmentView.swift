//
//  InlyAttachmentView.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: вложение внутри пузыря сообщения: фото и видео — миниатюра в пропорциях кадра (видео — значок «▶» и
//  длительность), документ — значок, имя и размер, голосовое — «слушать / пауза», дорожка проигрывания, длительность и
//  скорость. Поверх — состояние: «скачать», кольцо передачи, «недоступно».
//  Зачем: Ф9b (plans/2026-10-16-attachments.md) — вложения «как в WhatsApp»; данные приходят готовыми (InlyAttachmentModel).
//  Связи: InlyAttachmentModel, InlyMessageBubble, InlySymbol, InlySize.bubbleMedia*, InlySize.voiceTrack*.
//

import SwiftUI

/// Вложение в пузыре.
struct InlyAttachmentView: View {
    /// Данные вложения.
    let model: InlyAttachmentModel
    /// Касание: открыть файл или скачать.
    var onTap: () -> Void = {}
    /// Голосовое: слушать / пауза.
    var onPlay: () -> Void = {}
    /// Голосовое: следующая скорость.
    var onSpeed: () -> Void = {}

    /// Вид по типу вложения.
    var body: some View {
        switch model.kind {
        case .photo, .video: media
        case .file: file
        case .voice: voice
        }
    }

    // MARK: - Фото и видео

    /// Миниатюра в пропорциях кадра с состоянием поверх.
    private var media: some View {
        // Размер в пузыре.
        let size = mediaSize
        return ZStack {
            if let image = model.thumbnail {
                Image(uiImage: image).resizable().scaledToFill()
            } else {
                InlyColor.surfaceCardStroke
            }
            mediaOverlay
        }
        .frame(width: size.width, height: size.height)
        .overlay(alignment: .bottomLeading) {
            if model.kind == .video, !model.detail.isEmpty {
                Text(model.detail)
                    .inlyFont(.caption2Semibold)
                    .foregroundStyle(InlyColor.swipeForeground)
                    .padding(.horizontal, InlySpacing.xs)
                    .padding(.vertical, InlySpacing.xxxs)
                    .background(InlyColor.mediaScrim, in: Capsule())
                    .padding(InlySpacing.xs)
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: InlyRadius.cardCompact))
        .contentShape(Rectangle())
        .onTapGesture(perform: onTap)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel([model.title, model.detail].compactMap { $0 }.joined(separator: ", "))
        .accessibilityHint(model.actionLabel)
        .accessibilityAddTraits(.isButton)
    }

    /// Значок состояния поверх миниатюры.
    @ViewBuilder
    private var mediaOverlay: some View {
        switch model.state {
        case .ready:
            if model.kind == .video { badge(InlySymbol.playVideo) }
        case .download:
            badge(InlySymbol.download)
        case .transferring(let progress):
            ring(progress).frame(width: InlySize.minTapHeight, height: InlySize.minTapHeight)
        case .gone:
            badge(InlySymbol.fileGone)
        }
    }

    /// Крупный значок в тёмном круге.
    private func badge(_ symbol: String) -> some View {
        Image(sova: symbol)
            .inlyFont(.sheetTitle)
            .foregroundStyle(InlyColor.swipeForeground)
            .frame(width: InlySize.minTapHeight, height: InlySize.minTapHeight)
            .background(InlyColor.mediaScrim, in: Circle())
    }

    /// Размер миниатюры: большая сторона — `bubbleMediaMax`, меньшая — не меньше `bubbleMediaMin`.
    private var mediaSize: CGSize {
        // Ширина к высоте (нет данных — квадрат).
        let aspect = max(0.4, min(2.5, model.aspect ?? 1))
        if aspect >= 1 {
            return CGSize(width: InlySize.bubbleMediaMax, height: max(InlySize.bubbleMediaMin, InlySize.bubbleMediaMax / aspect))
        }
        return CGSize(width: max(InlySize.bubbleMediaMin, InlySize.bubbleMediaMax * aspect), height: InlySize.bubbleMediaMax)
    }

    // MARK: - Документ

    /// Значок, имя и размер.
    private var file: some View {
        HStack(spacing: InlySpacing.s) {
            stateIcon(idle: InlySymbol.document)
            VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                Text(model.title ?? "").inlyFont(.subheadlineEmphasized).lineLimit(2)
                Text(model.detail).inlyFont(.caption).foregroundStyle(InlyColor.textSecondary)
            }
        }
        .contentShape(Rectangle())
        .onTapGesture(perform: onTap)
        .accessibilityElement(children: .combine)
        .accessibilityHint(model.actionLabel)
        .accessibilityAddTraits(.isButton)
    }

    // MARK: - Голосовое

    /// «Слушать», дорожка, длительность и скорость.
    private var voice: some View {
        HStack(spacing: InlySpacing.s) {
            Button(action: model.state == .ready ? onPlay : onTap) {
                stateIcon(idle: model.isPlaying ? InlySymbol.pauseVoice : InlySymbol.playVoice)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(model.actionLabel)
            VStack(alignment: .leading, spacing: InlySpacing.xxs) {
                ZStack(alignment: .leading) {
                    Capsule().fill(InlyColor.progressTrack)
                    Capsule().fill(InlyColor.accent).frame(width: InlySize.voiceTrack * max(0, min(1, model.playback)))
                }
                .frame(width: InlySize.voiceTrack, height: InlySize.voiceTrackHeight)
                .accessibilityHidden(true)
                HStack(spacing: InlySpacing.s) {
                    Text(model.detail).inlyFont(.caption2).foregroundStyle(InlyColor.textSecondary)
                    if let speed = model.speedTitle {
                        Button(action: onSpeed) {
                            Text(speed)
                                .inlyFont(.caption2Bold)
                                .padding(.horizontal, InlySpacing.xs)
                                .padding(.vertical, InlySpacing.xxxs)
                                .background(InlyColor.progressTrack, in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    // MARK: - Общее

    /// Круглый значок слева: своё действие, «скачать», кольцо передачи или «недоступно».
    @ViewBuilder
    private func stateIcon(idle symbol: String) -> some View {
        Group {
            switch model.state {
            case .ready: Image(sova: symbol).inlyFont(.headline)
            case .download: Image(sova: InlySymbol.download).inlyFont(.sheetTitle)
            case .transferring(let progress): ring(progress)
            case .gone: Image(sova: InlySymbol.fileGone).inlyFont(.headline)
            }
        }
        .foregroundStyle(InlyColor.accent)
        .frame(width: InlySize.avatar, height: InlySize.avatar)
        .background(InlyColor.progressTrack, in: Circle())
    }

    /// Кольцо передачи: доля — дугой, без доли — системный индикатор.
    @ViewBuilder
    private func ring(_ progress: Double?) -> some View {
        if let progress {
            ZStack {
                Circle().stroke(InlyColor.progressTrack, lineWidth: InlySize.selectionStroke)
                Circle().trim(from: 0, to: max(0.02, min(1, progress)))
                    .stroke(InlyColor.accent, style: StrokeStyle(lineWidth: InlySize.selectionStroke, lineCap: .round))
                    .rotationEffect(.degrees(-90))
            }
            .padding(InlySpacing.xs)
        } else {
            ProgressView().tint(InlyColor.accent)
        }
    }
}

#if DEBUG
#Preview("Вложения в пузыре") {
    ScrollView {
        VStack(alignment: .leading, spacing: InlySpacing.m) {
            InlyAttachmentView(model: InlyAttachmentModel(kind: .photo, aspect: 4.0 / 3.0, detail: String("1.2 MB"), state: .download))
            InlyAttachmentView(model: InlyAttachmentModel(kind: .video, aspect: 9.0 / 16.0, detail: String("0:42"), state: .ready))
            InlyAttachmentView(model: InlyAttachmentModel(kind: .file, title: String("Report.pdf"), detail: String("820 KB"),
                                                          state: .transferring(0.4)))
            InlyAttachmentView(model: InlyAttachmentModel(kind: .voice, detail: String("0:07"), state: .ready, isPlaying: true,
                                                          playback: 0.35, speedTitle: String("1.5×")))
            InlyAttachmentView(model: InlyAttachmentModel(kind: .file, title: String("Old.zip"), detail: String("4 MB"), state: .gone))
        }
        .padding()
    }
    .inlyPreviewCanvas()
}
#endif
