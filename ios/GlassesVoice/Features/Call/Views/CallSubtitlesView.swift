//
//  CallSubtitlesView.swift
//  Inly · Звонок · Подвью
//
//  Что делает: субтитры звонка — реплики обеих сторон с подписью («Вы» / имя), промежуточные — полупрозрачные; список
//  сам прокручивается к последней реплике; направление текста — по языку реплики (ar/he справа налево). Поверх видео
//  собеседника — как в кино: последние реплики внизу на затемнении, левее своего превью.
//  Зачем: в переводном звонке видно, что сказал собеседник и как переведена ваша речь (план §3 «Где переводить»);
//  в видеозвонке с переводом субтитры обязательны и читаются на любом кадре (план finish-2.1, 7.2, владелец 17.10);
//  VoiceOver читает новые реплики (живая область).
//  Связи: CallSubtitle, `.inlyParagraphDirection`, InlyVideoCaption, CallActiveView.
//

import SwiftUI

/// Субтитры звонка.
struct CallSubtitlesView: View {
    /// Реплики.
    let lines: [CallSubtitle]
    /// Подпись реплики.
    let speaker: (CallSubtitle) -> String
    /// Реплика справа налево (ar/he).
    let isRightToLeft: (CallSubtitle) -> Bool
    /// Поверх видео собеседника: последние реплики внизу на затемнении.
    var overVideo = false
    /// Справа — своё превью камеры: субтитры поверх видео левее него.
    var leavesRoomForPreview = false

    /// Сколько последних реплик видно поверх видео.
    private static let captionLines = 3

    /// Список реплик или субтитры поверх видео.
    @ViewBuilder
    var body: some View {
        if overVideo { captions } else { list }
    }

    /// Последние реплики внизу, каждая на затемнении (поверх видео).
    private var captions: some View {
        VStack(alignment: .leading, spacing: InlySpacing.s) {
            ForEach(lines.suffix(Self.captionLines)) { line in
                InlyVideoCaption(speaker: speaker(line), speakerColor: color(line), text: line.text, isPartial: !line.isFinal,
                                 rightToLeft: isRightToLeft(line))
            }
        }
        .padding(.trailing, previewRoom)
        .padding(.bottom, InlySpacing.s)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomLeading)
        .accessibilityElement(children: .contain)
    }

    /// Место справа под своё превью.
    private var previewRoom: CGFloat {
        leavesRoomForPreview ? InlySize.videoTileWidth + InlySpacing.s : 0
    }

    /// Цвет подписи по говорящему.
    private func color(_ line: CallSubtitle) -> Color {
        line.speaker == .me ? InlyColor.languageUser : InlyColor.languageOther
    }

    /// Прокручиваемый список реплик.
    private var list: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: InlySpacing.m) {
                    ForEach(lines) { line in
                        VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                            Text(speaker(line))
                                .inlyFont(.caption2Semibold)
                                .foregroundStyle(color(line))
                            Text(line.text)
                                .inlyFont(.body)
                                .opacity(line.isFinal ? 1 : InlyOpacity.partial)
                                .inlyParagraphDirection(rightToLeft: isRightToLeft(line))
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .id(line.id)
                    }
                }
                .padding(.vertical, InlySpacing.s)
            }
            .onChange(of: lines.last?.id) { _, id in
                guard let id else { return }
                withAnimation { proxy.scrollTo(id, anchor: .bottom) }
            }
        }
        .frame(maxHeight: .infinity)
        .accessibilityElement(children: .contain)
    }
}

#if DEBUG
#Preview("Субтитры звонка") {
    CallSubtitlesView(lines: [
        CallSubtitle(id: 1, speaker: .me, text: String("Hola, ¿cómo estás?"), isFinal: true),
        CallSubtitle(id: 2, speaker: .peer, text: String("Hi! All good, thanks."), isFinal: true),
        CallSubtitle(id: 3, speaker: .me, text: String("Me alegra oír"), isFinal: false),
    ], speaker: { $0.speaker == .me ? String("You") : String("Anna") }, isRightToLeft: { _ in false })
    .inlyPreviewCanvas()
}

#Preview("Субтитры поверх видео") {
    CallSubtitlesView(lines: [
        CallSubtitle(id: 1, speaker: .me, text: String("Hola, ¿cómo estás?"), isFinal: true),
        CallSubtitle(id: 2, speaker: .peer, text: String("Hi! All good, thanks."), isFinal: true),
        CallSubtitle(id: 3, speaker: .me, text: String("Me alegra oír"), isFinal: false),
    ], speaker: { $0.speaker == .me ? String("You") : String("Anna") }, isRightToLeft: { _ in false },
    overVideo: true, leavesRoomForPreview: true)
    .background(InlyColor.mediaBackground)
}
#endif
