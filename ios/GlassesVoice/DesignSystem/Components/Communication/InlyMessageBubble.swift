//
//  InlyMessageBubble.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: пузырь сообщения чата «как в WhatsApp» — своё справа (акцентная заливка), чужое слева; сверху — метка
//  «Переслано» и цитата ответа, текст, внизу — время, «изменено» и галочки; реакция — капсулой под пузырём;
//  ошибка отправки — строкой под ним;
//  хвостик у верхнего угла — у первого пузыря подряд (InlyBubbleShape, 16.10); вложение — над подписью (InlyAttachmentView, Ф9b).
//  Зачем: 2.0-B, Ф9 (владелец 12.10: чат «как в WhatsApp»); все тексты приходят готовыми (ADR-0009).
//  Связи: ContactChatScreen (лента), CallChatSheet (чат с гостем в звонке), InlyColor, InlySymbol.
//

import SwiftUI

/// Пузырь сообщения.
struct InlyMessageBubble: View {
    /// Текст сообщения (удалённое — подпись «Сообщение удалено»).
    let text: String
    /// Время и «изменено» (уже собрано).
    let meta: String
    /// Значок перед временем (исчезающее сообщение, C-0068) — SF Symbol; `nil` — без него.
    var metaSymbol: String?
    /// Символ состояния своего сообщения (галочки); `nil` — без него.
    var statusSymbol: String?
    /// Состояние выделено акцентом («прочитано»).
    var statusHighlighted = false
    /// Подпись VoiceOver состояния («Доставлено»); `nil` — без неё.
    var statusLabel: String?
    /// Метка над текстом («Переслано»); `nil` — без неё.
    var header: String?
    /// Имя отправителя над текстом (группа); `nil` — без него.
    var sender: String?
    /// Цитата ответа: кому отвечали; `nil` — сообщение не ответ.
    var quoteTitle: String?
    /// Цитата ответа: начало текста.
    var quoteText: String?
    /// Реакции капсулой под пузырём; `nil` — без них.
    var reaction: String?
    /// Подпись под пузырём (ошибка отправки); `nil` — без неё.
    var footnote: String?
    /// Подпись — ошибка (цвет предупреждения).
    var footnoteIsError = false
    /// Своё сообщение (справа).
    var isMine = false
    /// Приглушённый вид (удалено).
    var isMuted = false
    /// Текст справа налево (ar/he).
    var rightToLeft = false
    /// Подсветить (переход к сообщению из цитаты или закрепа; 15.10).
    var highlighted = false
    /// Хвостик у верхнего угла — первый пузырь подряд с этой стороны (владелец 16.10).
    var showsTail = true
    /// Текст — Markdown (жирный, курсив, ссылки; ответы Inly, Ф9d); обычные сообщения — как написаны.
    var rendersMarkdown = false
    /// Касание цитаты — к исходному сообщению; nil — цитата не нажимается.
    var onQuoteTap: (() -> Void)?
    /// Вложение (Ф9b): фото, видео, документ, голосовое; текст тогда — подпись (может быть пустым).
    var attachment: InlyAttachmentModel?
    /// Касание вложения: открыть или скачать.
    var onAttachmentTap: () -> Void = {}
    /// Голосовое: слушать / пауза.
    var onVoicePlay: () -> Void = {}
    /// Голосовое: скорость.
    var onVoiceSpeed: () -> Void = {}
    /// Текст с готовыми отрезками стиля (подсветка упоминаний, C-0052); важнее `rendersMarkdown`.
    var attributedText: AttributedString?
    /// Карточка под текстом (превью ссылки, C-0053); `nil` — без неё. Готовая вью от экрана: кит не знает про ссылки.
    var linkCard: AnyView?

    /// Направление интерфейса: хвостик своего пузыря — у правого края, при ar/he — у левого.
    @Environment(\.layoutDirection) private var layoutDirection

    /// Пузырь у своего края.
    var body: some View {
        HStack {
            if isMine { Spacer(minLength: InlySpacing.bubbleOppositeInset) }
            VStack(alignment: isMine ? .trailing : .leading, spacing: InlySpacing.xxs) {
                bubble
                if let reaction {
                    Text(reaction)
                        .inlyFont(.footnote)
                        .padding(.horizontal, InlySpacing.badgeHorizontal)
                        .padding(.vertical, InlySpacing.badgeVertical)
                        .background(InlyColor.surfaceCard, in: Capsule())
                        .overlay(Capsule().stroke(InlyColor.surfaceCardStroke))
                        .padding(tailEdge, InlySize.bubbleTail)
                }
                if let footnote {
                    Text(footnote)
                        .inlyFont(.caption)
                        .foregroundStyle(footnoteIsError ? InlyColor.warning : InlyColor.textSecondary)
                        .padding(tailEdge, InlySize.bubbleTail)
                }
            }
            if !isMine { Spacer(minLength: InlySpacing.bubbleOppositeInset) }
        }
        .accessibilityElement(children: .combine)
    }

    /// Заливка, метка, цитата, текст, оригинал и низ пузыря (ширина — по содержимому, InlyBubbleLayout).
    private var bubble: some View {
        InlyBubbleLayout(spacing: InlySpacing.xxs) {
            if let header {
                Label(header, sova: InlySymbol.forward)
                    .inlyFont(.caption)
                    .foregroundStyle(InlyColor.textSecondary)
            }
            if let sender {
                Text(sender)
                    .inlyFont(.caption)
                    .foregroundStyle(InlyColor.accent)
                    .lineLimit(1)
                    .padding(.horizontal, captionInset)
            }
            if let quoteTitle {
                if let onQuoteTap {
                    quote(title: quoteTitle)
                        .contentShape(Rectangle())
                        .onTapGesture(perform: onQuoteTap)
                        .accessibilityAddTraits(.isButton)
                } else {
                    quote(title: quoteTitle)
                }
            }
            if let attachment {
                InlyAttachmentView(model: attachment, onTap: onAttachmentTap, onPlay: onVoicePlay, onSpeed: onVoiceSpeed)
            }
            if !text.isEmpty {
                bodyText
                    .inlyFont(.body)
                    .italic(isMuted)
                    .foregroundStyle(isMuted ? InlyColor.textSecondary : InlyColor.textPrimary)
                    // Направление письма без растяжения на всю ширину (пузырь — по тексту, 15.10).
                    .environment(\.layoutDirection, rightToLeft ? .rightToLeft : .leftToRight)
                    .textSelection(.enabled)
                    .padding(.horizontal, captionInset)
            }
            if let linkCard {
                // Карточка превью ссылки: под текстом, во всю ширину пузыря (C-0053).
                linkCard
                    .padding(.horizontal, captionInset)
            }
            HStack(spacing: InlySpacing.xxs) {
                if let metaSymbol {
                    // Значок таймера исчезающего — того же размера и цвета, что время (C-0068).
                    Image(sova: metaSymbol)
                        .inlyFont(.caption2)
                        .foregroundStyle(InlyColor.textSecondary)
                        .accessibilityHidden(true)
                }
                Text(meta).inlyFont(.caption2).foregroundStyle(InlyColor.textSecondary)
                if let statusSymbol {
                    Image(sova: statusSymbol)
                        .inlyFont(.caption2)
                        .foregroundStyle(statusHighlighted ? InlyColor.accent : InlyColor.textSecondary)
                        .accessibilityLabel(statusLabel ?? "")
                }
            }
            .padding(.horizontal, captionInset)
            .padding(.bottom, isMedia ? InlySpacing.xxs : 0)
        }
        .padding(isMedia ? InlySpacing.xxs : InlySpacing.bannerPadding)
        .padding(tailEdge, InlySize.bubbleTail)
        .background(fill, in: shape)
        // Заливка полупрозрачная: под ней ровный фон, чтобы узор переписки не спорил с текстом (C-0124).
        .background(InlyColor.screenBackground, in: shape)
        .inlyContrastStroke(shape)
        .overlay {
            if highlighted {
                shape.stroke(InlyColor.accent, lineWidth: InlySize.selectionStroke)
            }
        }
    }

    /// Фото или видео: поля пузыря узкие, подпись и время — со своим отступом (как в WhatsApp).
    private var isMedia: Bool { attachment?.kind == .photo || attachment?.kind == .video }

    /// Отступ подписи и времени под фото и видео.
    private var captionInset: CGFloat { isMedia ? InlySpacing.s : 0 }

    /// Сторона хвостика: своё — у заднего края, чужое — у переднего.
    private var tailEdge: Edge.Set { isMine ? .trailing : .leading }

    /// Контур пузыря с хвостиком (или полем под него).
    private var shape: InlyBubbleShape {
        InlyBubbleShape(edge: isMine ? .trailing : .leading, hasTail: showsTail, rightToLeft: layoutDirection == .rightToLeft)
    }

    /// Заливка пузыря: своё — акцентом, чужое — карточкой; подсвеченное — ярче.
    private var fill: Color {
        if highlighted { return InlyColor.accent.opacity(InlyOpacity.chipFill * 2) }
        return isMine ? InlyColor.accent.opacity(InlyOpacity.bannerFill) : InlyColor.surfaceCard
    }

    /// Текст пузыря: Markdown — ссылки нажимаются, переводы строк сохраняются; не разобрался — как есть.
    private var bodyText: Text {
        if let attributedText { return Text(attributedText) }
        guard rendersMarkdown,
              let attributed = try? AttributedString(markdown: text, options: .init(interpretedSyntax: .inlineOnlyPreservingWhitespace)) else {
            return Text(text)
        }
        return Text(attributed)
    }

    /// Цитата ответа: полоска, кому, начало текста.
    private func quote(title: String) -> some View {
        HStack(spacing: InlySpacing.xs) {
            Rectangle().fill(InlyColor.accent).frame(width: InlySize.quoteBar)
            VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                Text(title).inlyFont(.captionBold).foregroundStyle(InlyColor.accent)
                if let quoteText {
                    Text(quoteText).inlyFont(.caption).foregroundStyle(InlyColor.textSecondary).lineLimit(2)
                }
            }
        }
        .fixedSize(horizontal: false, vertical: true)
    }
}

#if DEBUG
#Preview("Пузырь сообщения") {
    ScrollView {
        VStack(spacing: InlySpacing.s) {
            InlyMessageBubble(text: String("Hi, how are you?"), meta: String("21:40"), sender: String("Bob"))
            InlyMessageBubble(text: String("All good, thanks!"), meta: String("21:41"), statusSymbol: InlySymbol.messageRead,
                              statusHighlighted: true, quoteTitle: String("Anna"), quoteText: String("Hola, ¿qué tal?"),
                              reaction: String("👍"), isMine: true)
            InlyMessageBubble(text: String("Call me tonight"), meta: String("21:42 · edited"), statusSymbol: InlySymbol.messageSent,
                              header: String("Forwarded"), isMine: true, showsTail: false)
            InlyMessageBubble(text: String("This message was deleted"), meta: String("21:43"), isMuted: true)
            InlyMessageBubble(text: String("Look at this"), meta: String("21:45"), statusSymbol: InlySymbol.messageRead, isMine: true,
                              attachment: InlyAttachmentModel(kind: .photo, aspect: 4.0 / 3.0, detail: String("1.2 MB"), state: .ready))
            InlyMessageBubble(text: "", meta: String("21:46"),
                              attachment: InlyAttachmentModel(kind: .voice, detail: String("0:07"), state: .ready, speedTitle: String("1×")))
            InlyMessageBubble(text: String("See you"), meta: String("21:44"), statusSymbol: InlySymbol.errorCircle,
                              footnote: String("Not sent — tap to retry"), footnoteIsError: true, isMine: true)
        }
        .padding()
    }
    .inlyPreviewCanvas()
}
#endif
