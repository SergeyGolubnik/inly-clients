//
//  InlyVideoNoteBubble.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: рисует видеокружок в ленте (C-0054, ADR-074): круг 220 pt с первым кадром и длительностью; касание —
//  проигрывание со звуком прямо в круге с кольцом прогресса по краю, повторное касание — пауза, конец файла — снова
//  первый кадр; не скачано — кнопка загрузки, идёт передача — кольцо, файл стёрт — значок «недоступно».
//  Зачем: кружок как в Telegram: без рамки пузыря и без полноэкранного просмотра, кадр играет на месте. Одновременно
//  играет один кружок: новый старт ставит прежний на паузу. Кадр — `AVPlayerLayer`, его можно обрезать кругом.
//  Связи: InlyAttachmentModel.State, InlySymbol, InlyColor; рисует ChatMessageView. Аналог на Android —
//  InlyVideoNoteBubble.kt.
//

@preconcurrency import AVFoundation
import Observation
import SwiftUI
import UIKit

/// Видеокружок в ленте.
struct InlyVideoNoteBubble: View {
    /// Файл кружка на телефоне; nil — файла нет.
    let fileURL: URL?
    /// Первый кадр для круга; nil — серый круг.
    let thumbnail: UIImage?
    /// Состояние файла (готово, скачать, передаётся, недоступно) — как у видео.
    let state: InlyAttachmentModel.State
    /// Длительность словами («0:07»).
    let duration: String
    /// Подпись VoiceOver «Воспроизвести».
    let playLabel: String
    /// Подпись VoiceOver «Пауза».
    let pauseLabel: String
    /// Касание значка загрузки: скачать файл.
    var onDownload: () -> Void = {}

    /// Проигрывание этого кружка: место в файле, кольцо и звук.
    @State private var playback = VideoNotePlayback()

    /// Сторона круга, pt.
    private static let side: CGFloat = 220
    /// Толщина кольца прогресса, pt.
    private static let ringWidth: CGFloat = 4

    /// Круг с кадром, состоянием файла, кольцом и длительностью.
    var body: some View {
        ZStack {
            picture
            fileState
            if playback.started {
                ring
                    .padding(Self.ringWidth / 2)
            }
            if !playback.started {
                durationLabel
            }
        }
        .frame(width: Self.side, height: Self.side)
        .background(InlyColor.surfaceCardStroke, in: Circle())
        .clipShape(Circle())
        .contentShape(Circle())
        .onTapGesture(perform: tap)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(accessibilityText)
        .accessibilityAddTraits(.isButton)
        // Уход из ленты: звук и кадр освобождаются, кольцо сбрасывается.
        .onDisappear(perform: playback.stop)
        // Новый файл (скачали, переслали) — кружок с начала.
        .onChange(of: fileURL) { _, _ in playback.stop() }
    }

    // MARK: - Кадр

    /// Кадр проигрывания вместо миниатюры; файла нет — подложка круга.
    @ViewBuilder
    private var picture: some View {
        if playback.started, let player = playback.player {
            VideoNotePlayerView(player: player)
        } else if let thumbnail {
            Image(uiImage: thumbnail).resizable().scaledToFill()
        }
    }

    /// Кольцо проигрывания: от верха по часовой, акцентом кита.
    private var ring: some View {
        Circle()
            .trim(from: 0, to: max(0, min(1, playback.progress)))
            .stroke(InlyColor.accent, style: StrokeStyle(lineWidth: Self.ringWidth, lineCap: .round))
            .rotationEffect(.degrees(-90))
            .accessibilityHidden(true)
    }

    /// Длительность снизу круга: подпись, пока кружок не играет.
    private var durationLabel: some View {
        VStack {
            Spacer(minLength: 0)
            Text(duration)
                .inlyFont(.caption2Semibold)
                .foregroundStyle(InlyColor.swipeForeground)
                .padding(.horizontal, InlySpacing.xs)
                .padding(.vertical, InlySpacing.xxxs)
                .background(InlyColor.mediaScrim, in: Capsule())
                .padding(InlySpacing.s)
        }
        .accessibilityHidden(true)
    }

    // MARK: - Состояние файла

    /// Состояние файла в центре круга: загрузка, передача или «недоступно».
    @ViewBuilder
    private var fileState: some View {
        switch state {
        case .ready: EmptyView()
        case .download: badge(InlySymbol.download)
        case .transferring(let progress): transferRing(progress)
        case .gone: badge(InlySymbol.fileGone)
        }
    }

    /// Крупный значок в тёмном круге поверх кадра.
    private func badge(_ symbol: String) -> some View {
        Image(sova: symbol)
            .inlyFont(.sheetTitle)
            .foregroundStyle(InlyColor.swipeForeground)
            .frame(width: InlySize.minTapHeight, height: InlySize.minTapHeight)
            .background(InlyColor.mediaScrim, in: Circle())
            .accessibilityHidden(true)
    }

    /// Кольцо передачи: доля — дугой, без доли — системный индикатор.
    @ViewBuilder
    private func transferRing(_ progress: Double?) -> some View {
        if let progress {
            ZStack {
                Circle().stroke(InlyColor.progressTrack, lineWidth: InlySize.selectionStroke)
                Circle().trim(from: 0, to: max(0.02, min(1, progress)))
                    .stroke(InlyColor.accent, style: StrokeStyle(lineWidth: InlySize.selectionStroke, lineCap: .round))
                    .rotationEffect(.degrees(-90))
            }
            .padding(InlySpacing.xl)
            .accessibilityHidden(true)
        } else {
            ProgressView().tint(InlyColor.accent)
        }
    }

    // MARK: - Касание

    /// Касание: скачать файл, начать или приостановить проигрывание.
    private func tap() {
        switch state {
        case .download: onDownload()
        case .ready:
            guard let fileURL else { return }
            playback.toggle(fileURL)
        case .transferring, .gone: break
        }
    }

    /// Подпись VoiceOver: что делает касание и сколько длится.
    private var accessibilityText: String {
        [playback.started ? pauseLabel : playLabel, duration].filter { !$0.isEmpty }.joined(separator: ", ")
    }
}

/// Проигрывание кружка на месте: один кружок играет одновременно, кольцо — по месту в файле.
@Observable
private final class VideoNotePlayback {
    /// Кружок, который играет сейчас: новый старт ставит прежний на паузу.
    private static weak var playing: VideoNotePlayback?
    /// Как часто обновляется кольцо, секунды.
    private static let tick = 0.05

    /// Кружок играет.
    private(set) var isPlaying = false
    /// Кадр проигрывания вместо миниатюры (играет или стоит на паузе).
    private(set) var started = false
    /// Доля проигранного, 0…1.
    private(set) var progress = 0.0
    /// Плеер файла; nil — не создавали или освободили.
    private(set) var player: AVPlayer?
    /// Файл плеера: сменился — плеер пересоздаётся.
    private var file: URL?
    /// Наблюдатель места проигрывания.
    private var observer: Any?
    /// Наблюдатель конца файла.
    private var endObserver: NSObjectProtocol?

    /// Касание «играть»: прежний кружок замолкает, этот продолжает с места паузы или с начала.
    func toggle(_ url: URL) {
        if isPlaying {
            pause()
            return
        }
        Self.playing?.pause()
        makePlayer(url)
        Self.playing = self
        started = true
        player?.play()
        isPlaying = true
    }

    /// Пауза: кадр и место в файле остаются, звук замолкает.
    func pause() {
        player?.pause()
        isPlaying = false
        if Self.playing === self { Self.playing = nil }
    }

    /// Стоп: к первому кадру, звук и плеер освобождаются (уход из ленты, новый файл).
    func stop() {
        pause()
        teardown()
        started = false
        progress = 0
    }

    /// Плеер для файла: место проигрывания — раз в `tick`, конец файла — снова первый кадр.
    private func makePlayer(_ url: URL) {
        guard player == nil || file != url else { return }
        teardown()
        file = url
        let item = AVPlayerItem(url: url)
        let player = AVPlayer(playerItem: item)
        self.player = player
        observer = player.addPeriodicTimeObserver(forInterval: CMTime(seconds: Self.tick, preferredTimescale: 600), queue: .main) {
            [weak self] time in
            Task { @MainActor in self?.update(time) }
        }
        endObserver = NotificationCenter.default.addObserver(forName: .AVPlayerItemDidPlayToEndTime, object: item, queue: .main) {
            [weak self] _ in
            Task { @MainActor in self?.rewind() }
        }
    }

    /// Место в файле → доля кольца.
    @MainActor
    private func update(_ time: CMTime) {
        guard let seconds = player?.currentItem?.duration.seconds, seconds.isFinite, seconds > 0 else { return }
        progress = max(0, min(1, time.seconds / seconds))
    }

    /// Конец файла: снова первый кадр, кольцо с нуля.
    @MainActor
    private func rewind() {
        player?.pause()
        player?.seek(to: .zero)
        isPlaying = false
        started = false
        progress = 0
        if Self.playing === self { Self.playing = nil }
    }

    /// Освобождает плеер и его наблюдателей.
    private func teardown() {
        if let observer, let player { player.removeTimeObserver(observer) }
        observer = nil
        if let endObserver { NotificationCenter.default.removeObserver(endObserver) }
        endObserver = nil
        player?.pause()
        player = nil
        file = nil
    }
}

/// Кадр кружка в круге: слой `AVPlayerLayer`, кадр заполняет круг.
private struct VideoNotePlayerView: UIViewRepresentable {
    /// Плеер кружка.
    let player: AVPlayer

    /// Вид со слоем кадра и плеером.
    func makeUIView(context: Context) -> VideoNotePlayerSurface {
        let view = VideoNotePlayerSurface()
        view.playerLayer.videoGravity = .resizeAspectFill
        view.playerLayer.player = player
        return view
    }

    /// Плеер сменился — слой переключается на новый.
    func updateUIView(_ view: VideoNotePlayerSurface, context: Context) {
        if view.playerLayer.player !== player { view.playerLayer.player = player }
    }
}

/// Вид со слоем кадра вместо обычного слоя.
private final class VideoNotePlayerSurface: UIView {
    /// Слой вида — кадр видео.
    override class var layerClass: AnyClass { AVPlayerLayer.self }

    /// Слой кадра.
    var playerLayer: AVPlayerLayer {
        // Свой `layer` создан как `AVPlayerLayer` (см. `layerClass`).
        layer as! AVPlayerLayer
    }
}

#if DEBUG
#Preview("Кружок в ленте") {
    ScrollView {
        VStack(spacing: InlySpacing.m) {
            InlyVideoNoteBubble(fileURL: nil, thumbnail: nil, state: .ready, duration: String("0:07"),
                                playLabel: String("Play video message"), pauseLabel: String("Pause video message"))
            InlyVideoNoteBubble(fileURL: nil, thumbnail: nil, state: .download, duration: String("0:07"),
                                playLabel: String("Play video message"), pauseLabel: String("Pause video message"))
            InlyVideoNoteBubble(fileURL: nil, thumbnail: nil, state: .transferring(0.4), duration: String("0:07"),
                                playLabel: String("Play video message"), pauseLabel: String("Pause video message"))
            InlyVideoNoteBubble(fileURL: nil, thumbnail: nil, state: .gone, duration: String("0:07"),
                                playLabel: String("Play video message"), pauseLabel: String("Pause video message"))
        }
        .padding()
    }
    .inlyPreviewCanvas()
}
#endif
