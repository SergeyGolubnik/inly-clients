//
//  InlyVideoNoteRecorderView.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: круг предпросмотра записи видеокружка (C-0054, ADR-074): кадр фронтальной камеры в круге, по краю —
//  кольцо прогресса до предела записи, под кругом — сколько записано и кнопка смены камеры.
//  Зачем: кружок пишется «на месте», как в Telegram: человек видит себя, пока держит кнопку, и понимает, сколько
//  осталось до автоматической отправки. Сессия камеры приходит готовая: кит не знает ни модели экрана, ни записи.
//  Связи: рисует ContactChatScreen; сессию и время готовит VideoNoteRecorder (Services/Messages); аналог на Android —
//  InlyVideoNoteRecorderView.kt. Слой кадра — `AVCaptureVideoPreviewLayer`, обрезанный кругом.
//

@preconcurrency import AVFoundation
import SwiftUI
import UIKit

/// Круг предпросмотра записи видеокружка.
struct InlyVideoNoteRecorderView: View {
    /// Сессия камеры записи (её ведёт `VideoNoteRecorder`).
    let session: AVCaptureSession
    /// Сколько записано до предела, 0…1.
    let progress: Double
    /// Записано словами («0:07»).
    let elapsed: String
    /// Подпись VoiceOver кнопки смены камеры.
    let flipLabel: String
    /// Смена камеры посреди записи.
    var onFlip: () -> Void = {}

    /// Сторона круга, pt.
    private static let side: CGFloat = 240
    /// Толщина кольца прогресса, pt.
    private static let ringWidth: CGFloat = 4

    /// Круг с кадром камеры, кольцом, временем и сменой камеры.
    var body: some View {
        VStack(spacing: InlySpacing.xs) {
            ZStack {
                VideoNoteCameraView(session: session)
                    .clipShape(Circle())
                ring
                    // Половина толщины внутрь: кольцо целиком лежит в круге и не обрезается его формой.
                    .padding(Self.ringWidth / 2)
            }
            .frame(width: Self.side, height: Self.side)
            HStack(spacing: InlySpacing.s) {
                Text(elapsed)
                    .inlyFont(.bodyEmphasized)
                    .monospacedDigit()
                    .foregroundStyle(InlyColor.textPrimary)
                InlyIconButton(symbol: InlySymbol.cameraFlip, accessibilityLabel: flipLabel, style: .muted, action: onFlip)
            }
        }
        .padding(.vertical, InlySpacing.xs)
        .accessibilityElement(children: .contain)
    }

    /// Кольцо записи: приглушённая дорожка и дуга акцентом от верха по часовой.
    private var ring: some View {
        ZStack {
            Circle().stroke(InlyColor.progressTrack, lineWidth: Self.ringWidth)
            Circle()
                .trim(from: 0, to: max(0, min(1, progress)))
                .stroke(InlyColor.accent, style: StrokeStyle(lineWidth: Self.ringWidth, lineCap: .round))
                .rotationEffect(.degrees(-90))
        }
        .accessibilityHidden(true)
    }
}

/// Кадр камеры в круге: слой `AVCaptureVideoPreviewLayer`, кадр заполняет круг.
private struct VideoNoteCameraView: UIViewRepresentable {
    /// Сессия камеры записи.
    let session: AVCaptureSession

    /// Вид со слоем предпросмотра и сессией записи.
    func makeUIView(context: Context) -> VideoNotePreviewView {
        let view = VideoNotePreviewView()
        view.previewLayer.videoGravity = .resizeAspectFill
        view.previewLayer.session = session
        return view
    }

    /// Сессия сменилась (новая запись) — слой переключается на неё.
    func updateUIView(_ view: VideoNotePreviewView, context: Context) {
        if view.previewLayer.session !== session { view.previewLayer.session = session }
    }
}

/// Вид со слоем предпросмотра камеры вместо обычного слоя.
private final class VideoNotePreviewView: UIView {
    /// Слой вида — предпросмотр камеры.
    override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }

    /// Слой предпросмотра камеры.
    var previewLayer: AVCaptureVideoPreviewLayer {
        // Свой `layer` создан как `AVCaptureVideoPreviewLayer` (см. `layerClass`).
        layer as! AVCaptureVideoPreviewLayer
    }
}

#if DEBUG
#Preview("Круг записи кружка") {
    VStack {
        // В превью камеры нет: круг остаётся тёмным, кольцо и подписи видны.
        InlyVideoNoteRecorderView(session: AVCaptureSession(), progress: 0.35, elapsed: String("0:21"),
                                  flipLabel: String("Switch camera"))
    }
    .inlyPreviewCanvas()
}
#endif
