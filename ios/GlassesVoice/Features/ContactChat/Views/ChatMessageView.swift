//
//  ChatMessageView.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: сообщение ленты — пузырь кита и меню долгого нажатия «как в WhatsApp»: реакции, ответить, переслать,
//  копировать, изменить, отправить ещё раз, пожаловаться (группа), удалить; касание «не отправлено» — повтор отправки.
//  Видеокружок (C-0054) — кругом без фона пузыря: проигрывание на месте, время и галочки под ним.
//  Свайп вправо — «Ответить», влево — «Переслать»; касание цитаты — к исходному; «Закрепить» в меню (приёмка 15.10).
//  Опрос группы (C-0070) — карточкой под заголовком пузыря; у него нет правки и пересылки, зато есть голос, отмена
//  голоса и закрытие своего опроса (пункты меню).
//  Стикер (C-0072) — картинка 160 pt без пузыря: цитата и «Переслано» над ней, время и галочки — плашкой поверх
//  правого нижнего угла, реакции — капсулой под картинкой; правки и копирования у стикера нет.
//  В группе «@Имя» в тексте подсвечено акцентом кита, упоминание меня — ещё и подложкой (C-0052).
//  Зачем: 2.0-B, Ф9 (владелец 12.10); пункты меню зависят от `ChatMessageRow` (что можно), действие уходит одним
//  замыканием.
//  Связи: InlyMessageBubble, InlyVideoNoteBubble, ChatMessageRow, ChatMessageAction, ContactChatScreen.
//

import SwiftUI

/// Сообщение ленты с меню.
struct ChatMessageView: View {
    /// Сообщение.
    let row: ChatMessageRow
    /// Файл видеокружка на телефоне для проигрывания на месте (C-0054); nil — файла нет.
    var videoNoteURL: URL?
    /// Наборы стикеров на устройстве (картинка стикера в ленте, C-0072); nil — только эмодзи.
    var stickers: StickerStore?
    /// Довести ленту до появившейся кнопки голосования.
    var onShowVoteButton: () -> Void = {}
    /// Намерение.
    let onAction: (ChatMessageAction) -> Void

    /// Сдвиг пузыря пальцем (вправо — «Ответить», влево — «Переслать»).
    @State private var swipe: CGFloat = 0
    /// Открыть ссылку превью в системном браузере (C-0053).
    @Environment(\.openURL) private var openURL

    /// Пузырь с касанием, свайпом и меню.
    var body: some View {
        content
            .contextMenu { if !row.isDeleted { menu } }
            .offset(x: swipe)
            .background(alignment: swipe > 0 ? .leading : .trailing) { swipeIcon }
            .gesture(InlyHorizontalPan(onChange: dragged, onEnd: released))
            .sensoryFeedback(.impact(weight: .light), trigger: abs(swipe) >= InlySpacing.messageSwipeThreshold)
    }

    /// Сообщение по виду: стикер — картинкой без пузыря (C-0072), кружок кругом (C-0054), остальное — пузырём кита.
    @ViewBuilder
    private var content: some View {
        if row.sticker != nil || row.ownStickerEmoji != nil {
            stickerBubble
                .contentShape(Rectangle())
                // Своя картинка не скачалась сама — касание качает её.
                .onTapGesture { onAction(row.attachment?.state == .download ? .openAttachment : .tap) }
        } else if let sos = row.sos {
            // SOS (C-0117): касание — повтор, если не ушёл.
            ChatSosCard(row: row, sos: sos, onAction: onAction)
                .contentShape(Rectangle())
                .onTapGesture { onAction(.tap) }
        } else if let arrival = row.arrival {
            // Отметка (C-0121): касание — повтор, если не ушла.
            ChatArrivalCard(row: row, arrival: arrival, onAction: onAction)
                .contentShape(Rectangle())
                .onTapGesture { onAction(.tap) }
        } else if let location = row.location {
            // Геопозиция (C-0118): касание — карта.
            ChatLocationCard(row: row, location: location, onAction: onAction)
                .contentShape(Rectangle())
                .onTapGesture { onAction(location.hasPoint ? .showLocation : .tap) }
        } else if row.isVideoNote {
            videoNote
        } else {
            bubble
                .contentShape(Rectangle())
                .onTapGesture { onAction(.tap) }
        }
    }

    /// Пузырь кита.
    private var bubble: some View {
        InlyMessageBubble(text: row.text, meta: row.meta, metaSymbol: row.disappearing ? ChatMessageRow.timerSymbol : nil,
                          statusSymbol: row.statusSymbol,
                          statusHighlighted: row.statusHighlighted, statusLabel: row.statusLabel, header: row.header,
                          sender: row.senderName,
                          quoteTitle: row.quoteTitle, quoteText: row.quoteText, reaction: row.reaction, footnote: row.footnote,
                          footnoteIsError: row.footnoteIsError, isMine: row.isMine, isMuted: row.isDeleted,
                          rightToLeft: row.rightToLeft, highlighted: row.highlighted, showsTail: row.showsTail,
                          onQuoteTap: row.replyToID == nil ? nil : { onAction(.openQuote) }, attachment: row.attachment,
                          onAttachmentTap: { onAction(.openAttachment) }, onVoicePlay: { onAction(.playVoice) },
                          onVoiceSpeed: { onAction(.voiceSpeed) }, attributedText: mentionText, linkCard: card)
    }

    /// Видеокружок: круг без фона пузыря; «Переслано» — над ним, время и галочки — под ним, как у фото без подписи.
    /// Касание играет кружок, полноэкранного просмотра нет; меню — долгим нажатием, как у остальных.
    private var videoNote: some View {
        HStack {
            if row.isMine { Spacer(minLength: InlySpacing.bubbleOppositeInset) }
            VStack(alignment: row.isMine ? .trailing : .leading, spacing: InlySpacing.xxs) {
                if let header = row.header {
                    Label(header, sova: InlySymbol.forward)
                        .inlyFont(.caption)
                        .foregroundStyle(InlyColor.textSecondary)
                }
                InlyVideoNoteBubble(fileURL: videoNoteURL, thumbnail: row.attachment?.thumbnail,
                                    state: row.attachment?.state ?? .gone, duration: row.attachment?.detail ?? "",
                                    playLabel: L10n.Chat.videoNotePlay, pauseLabel: L10n.Chat.videoNotePause,
                                    onDownload: { onAction(.openAttachment) })
                videoNoteMeta
                if let footnote = row.footnote {
                    Text(footnote)
                        .inlyFont(.caption)
                        .foregroundStyle(row.footnoteIsError ? InlyColor.warning : InlyColor.textSecondary)
                        .onTapGesture { if row.canRetry { onAction(.retry) } }
                }
            }
            if !row.isMine { Spacer(minLength: InlySpacing.bubbleOppositeInset) }
        }
    }

    /// Время и галочки под кружком: мелким текстом, как у фото без подписи; исчезающий — со значком таймера (C-0068).
    private var videoNoteMeta: some View {
        HStack(spacing: InlySpacing.xxs) {
            if row.disappearing {
                Image(sova: ChatMessageRow.timerSymbol)
                    .inlyFont(.caption2)
                    .foregroundStyle(InlyColor.textSecondary)
                    .accessibilityHidden(true)
            }
            Text(row.meta)
                .inlyFont(.caption2)
                .foregroundStyle(InlyColor.textSecondary)
            if let statusSymbol = row.statusSymbol {
                Image(sova: statusSymbol)
                    .inlyFont(.caption2)
                    .foregroundStyle(row.statusHighlighted ? InlyColor.accent : InlyColor.textSecondary)
                    .accessibilityLabel(row.statusLabel ?? "")
            }
        }
    }

    /// Сторона стикера в ленте (pt, как у Android).
    private static let stickerSide: CGFloat = 160

    /// Стикер (C-0072): картинка без фона пузыря; «Переслано», имя отправителя и цитата ответа — над ней (как у фото),
    /// время и галочки — плашкой поверх правого нижнего угла (непрозрачный фон кита, ERR-0114), реакция — капсулой
    /// под картинкой, как у фото.
    private var stickerBubble: some View {
        HStack {
            if row.isMine { Spacer(minLength: InlySpacing.bubbleOppositeInset) }
            VStack(alignment: row.isMine ? .trailing : .leading, spacing: InlySpacing.xxs) {
                if let header = row.header {
                    Label(header, sova: InlySymbol.forward)
                        .inlyFont(.caption)
                        .foregroundStyle(InlyColor.textSecondary)
                }
                if let sender = row.senderName {
                    Text(sender)
                        .inlyFont(.caption)
                        .foregroundStyle(InlyColor.accent)
                        .lineLimit(1)
                }
                if let quoteTitle = row.quoteTitle {
                    if row.replyToID == nil {
                        quote(title: quoteTitle)
                    } else {
                        quote(title: quoteTitle)
                            .contentShape(Rectangle())
                            .onTapGesture { onAction(.openQuote) }
                            .accessibilityAddTraits(.isButton)
                    }
                }
                stickerImage
                    .overlay(alignment: .bottomTrailing) { stickerMeta.padding(InlySpacing.xxs) }
                if let reaction = row.reaction {
                    Text(reaction)
                        .inlyFont(.footnote)
                        .padding(.horizontal, InlySpacing.badgeHorizontal)
                        .padding(.vertical, InlySpacing.badgeVertical)
                        .background(InlyColor.surfaceCard, in: Capsule())
                        .overlay(Capsule().stroke(InlyColor.surfaceCardStroke))
                }
                if let footnote = row.footnote {
                    Text(footnote)
                        .inlyFont(.caption)
                        .foregroundStyle(row.footnoteIsError ? InlyColor.warning : InlyColor.textSecondary)
                        .onTapGesture { if row.canRetry { onAction(.retry) } }
                }
            }
            if !row.isMine { Spacer(minLength: InlySpacing.bubbleOppositeInset) }
        }
    }

    /// Картинка стикера 160 pt; наборов нет (превью, тесты) — крупный эмодзи по центру.
    @ViewBuilder
    private var stickerImage: some View {
        if let sticker = row.sticker {
            if let store = stickers {
                StickerImage(sticker: sticker, store: store, side: Self.stickerSide)
            } else {
                stickerEmoji(sticker.emoji)
            }
        } else if let emoji = row.ownStickerEmoji {
            // Свой стикер (C-0126): картинка вложения, пока её нет — эмодзи.
            if let picture = row.attachment?.thumbnail {
                Image(uiImage: picture)
                    .resizable()
                    .scaledToFit()
                    .frame(width: Self.stickerSide, height: Self.stickerSide)
                    .accessibilityLabel(L10n.Chat.previewSticker(emoji))
            } else {
                stickerEmoji(emoji)
            }
        }
    }

    /// Крупный эмодзи на месте картинки.
    private func stickerEmoji(_ emoji: String) -> some View {
        Text(emoji)
            .font(.system(size: Self.stickerSide * Self.stickerEmojiScale))
            .frame(width: Self.stickerSide, height: Self.stickerSide)
            .accessibilityLabel(L10n.Chat.previewSticker(emoji))
    }

    /// Доля стороны стикера для эмодзи-запасного.
    private static let stickerEmojiScale: CGFloat = 0.6

    /// Плашка поверх стикера: время, значок таймера и галочки. Фон непрозрачный (ERR-0114), радиус кита.
    private var stickerMeta: some View {
        HStack(spacing: InlySpacing.xxs) {
            if row.disappearing {
                Image(sova: ChatMessageRow.timerSymbol)
                    .inlyFont(.caption2)
                    .foregroundStyle(InlyColor.textSecondary)
                    .accessibilityHidden(true)
            }
            Text(row.meta)
                .inlyFont(.caption2)
                .foregroundStyle(InlyColor.textSecondary)
            if let statusSymbol = row.statusSymbol {
                Image(sova: statusSymbol)
                    .inlyFont(.caption2)
                    .foregroundStyle(row.statusHighlighted ? InlyColor.accent : InlyColor.textSecondary)
                    .accessibilityLabel(row.statusLabel ?? "")
            }
        }
        .padding(.horizontal, InlySpacing.xxs)
        .padding(.vertical, InlySpacing.xxxs)
        .background(InlyColor.surfaceCard, in: RoundedRectangle(cornerRadius: InlyRadius.cardCompact))
        .overlay(RoundedRectangle(cornerRadius: InlyRadius.cardCompact).stroke(InlyColor.surfaceCardStroke))
    }

    /// Цитата ответа над стикером: полоска акцента, кому отвечали, начало текста — как у пузыря.
    private func quote(title: String) -> some View {
        HStack(spacing: InlySpacing.xs) {
            Rectangle().fill(InlyColor.accent).frame(width: InlySize.quoteBar)
            VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                Text(title).inlyFont(.captionBold).foregroundStyle(InlyColor.accent)
                if let quoteText = row.quoteText {
                    Text(quoteText).inlyFont(.caption).foregroundStyle(InlyColor.textSecondary).lineLimit(2)
                }
            }
        }
        .fixedSize(horizontal: false, vertical: true)
    }

    /// Текст пузыря с подсветкой упоминаний; nil — упоминаний нет (обычный текст).
    private var mentionText: AttributedString? {
        guard !row.mentions.isEmpty, !row.text.isEmpty else { return nil }
        return Self.highlighted(row.text, row.mentions, mentionsMe: row.mentionsMe, mine: row.isMine)
    }

    /// Текст с отрезками «@Имя»: цвет акцента кита и полужирный, упоминание меня — ещё и фоном акцента (C-0052).
    /// Отрезки — смещения UTF-16 (как `NSRange`), проверены ядром; выходящие за текст здесь пропускаются.
    static func highlighted(_ text: String, _ mentions: [ChatMention], mentionsMe: Bool, mine: Bool = false) -> AttributedString {
        let ns = text as NSString
        // Стиль упоминания: акцент и полужирное начертание; меня упомянули — ещё и подложка.
        var style = AttributeContainer()
        // На своём пузыре фон уже акцентный: только полужирный, иначе упоминание не видно.
        if !mine { style.foregroundColor = InlyColor.accent }
        style.inlinePresentationIntent = .stronglyEmphasized
        if mentionsMe { style.backgroundColor = InlyColor.accent.opacity(InlyOpacity.chipFill) }
        // Текст по кускам: до упоминания, сам отрезок, после — как есть.
        var out = AttributedString()
        var cursor = 0
        for mention in mentions.sorted(by: { $0.offset < $1.offset }) {
            let start = mention.offset, end = min(mention.end, ns.length)
            guard start >= cursor, end > start else { continue }
            out += AttributedString(ns.substring(with: NSRange(location: cursor, length: start - cursor)))
            out += AttributedString(ns.substring(with: NSRange(location: start, length: end - start)), attributes: style)
            cursor = end
        }
        out += AttributedString(ns.substring(from: cursor))
        return out
    }

    /// Карточка под текстом пузыря: опрос (C-0070) или превью ссылки (C-0053); nil — карточки нет.
    /// У опроса текста в пузыре нет — карточка и есть содержимое; касания уходят одним замыканием пузыря.
    private var card: AnyView? {
        guard let poll = row.poll else { return linkCard }
        return AnyView(ChatPollCard(poll: poll, onVote: { onAction(.votePoll($0)) },
                                    onVoters: { onAction(.showPollVoters) }, onShowVoteButton: onShowVoteButton))
    }

    /// Карточка превью ссылки под текстом (C-0053); nil — превью нет.
    private var linkCard: AnyView? {
        guard let preview = row.linkPreview else { return nil }
        return AnyView(linkCard(preview, image: row.linkImage))
    }

    /// Карточка превью: полоска акцента слева, сайт, заголовок, описание и картинка во всю ширину.
    /// Касание открывает ссылку в браузере телефона (как на Android).
    private func linkCard(_ preview: LinkPreview, image: InlyAttachmentModel?) -> some View {
        // Сайт: из превью, иначе — хост ссылки.
        let site = preview.site ?? ContactChatViewModel.host(of: preview.url)
        return VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
            // Сайт: мелким акцентом, как подпись цитаты.
            if let site, !site.isEmpty {
                Text(site)
                    .inlyFont(.captionBold)
                    .foregroundStyle(InlyColor.accent)
                    .lineLimit(1)
            }
            // Заголовок страницы: полужирным, не больше двух строк.
            if let title = preview.title, !title.isEmpty {
                Text(title)
                    .inlyFont(.subheadlineEmphasized)
                    .foregroundStyle(InlyColor.textPrimary)
                    .lineLimit(2)
            }
            // Описание страницы: вторичным цветом, не больше трёх строк.
            if let description = preview.description, !description.isEmpty {
                Text(description)
                    .inlyFont(.footnote)
                    .foregroundStyle(InlyColor.textSecondary)
                    .lineLimit(3)
            }
            if let image { linkImage(image) }
        }
        .padding(.leading, InlySpacing.xs)
        .frame(maxWidth: .infinity, alignment: .leading)
        // Полоска акцента слева — как у цитаты ответа.
        .overlay(alignment: .leading) {
            Rectangle().fill(InlyColor.accent).frame(width: InlySize.quoteBar)
        }
        .contentShape(Rectangle())
        .onTapGesture {
            guard let url = URL(string: preview.url) else { return }
            openURL(url)
        }
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isButton)
        .accessibilityHint(L10n.Chat.linkPreviewOpen)
    }

    /// Картинка карточки во всю ширину: миниатюра из папки вложений, пока её нет — подложка как у фото.
    private func linkImage(_ image: InlyAttachmentModel) -> some View {
        Rectangle()
            .fill(InlyColor.surfaceCardStroke)
            // Пропорции кадра в пределах пузыря: вертикальные картинки не вытягивают ленту.
            .aspectRatio(linkImageAspect(image), contentMode: .fit)
            .overlay {
                if let thumbnail = image.thumbnail {
                    Image(uiImage: thumbnail).resizable().scaledToFill()
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: InlyRadius.cardCompact))
    }

    /// Ширина к высоте картинки карточки — в тех же пределах, что фото в пузыре (нет кадра — квадрат).
    private func linkImageAspect(_ image: InlyAttachmentModel) -> CGFloat {
        let narrowest = InlySize.bubbleMediaMin / InlySize.bubbleMediaMax
        let widest = InlySize.bubbleMediaMax / InlySize.bubbleMediaMin
        return max(narrowest, min(widest, image.aspect ?? 1))
    }

    /// Значок под пузырём, пока его тянут: «Ответить» слева, «Переслать» справа.
    @ViewBuilder
    private var swipeIcon: some View {
        if swipe != 0 {
            Image(sova: swipe > 0 ? InlySymbol.reply : InlySymbol.forward)
                .inlyFont(.headline)
                .foregroundStyle(InlyColor.accent)
                .opacity(min(1, abs(swipe) / InlySpacing.messageSwipeThreshold))
                .padding(.horizontal, InlySpacing.m)
                .accessibilityHidden(true)
        }
    }

    /// Палец двигается: вправо — только если можно ответить, влево — если можно переслать; дальше порога — туго.
    private func dragged(_ offset: CGFloat) {
        guard !row.isDeleted, offset > 0 ? row.canReply : row.canForward else { swipe = 0; return }
        // Сдвиг с «резинкой» за порогом.
        let limit = InlySpacing.messageSwipeThreshold
        let distance = abs(offset)
        let eased = distance <= limit ? distance : limit + (distance - limit) * 0.3
        swipe = offset > 0 ? eased : -eased
    }

    /// Палец отпущен: за порогом — ответить / переслать; пузырь возвращается на место.
    private func released(_ offset: CGFloat, _ velocity: CGFloat) {
        if swipe >= InlySpacing.messageSwipeThreshold { onAction(.reply) }
        if swipe <= -InlySpacing.messageSwipeThreshold { onAction(.forward) }
        withAnimation(.snappy) { swipe = 0 }
    }

    /// Пункты меню долгого нажатия.
    @ViewBuilder
    private var menu: some View {
        if row.canReact {
            Menu {
                ForEach(MessagesTuning.reactions, id: \.self) { emoji in
                    Button(emoji) { onAction(.react(emoji)) }
                }
            } label: {
                Label(L10n.Chat.menuReact, sova: InlySymbol.reaction)
            }
        }
        if row.canReply { Button { onAction(.reply) } label: { Label(L10n.Chat.menuReply, sova: InlySymbol.reply) } }
        if row.canPin {
            Button { onAction(.pin) } label: { Label(row.isPinned ? L10n.Chat.listUnpin : L10n.Chat.listPin, sova: InlySymbol.pinMessage) }
        }
        if row.canForward { Button { onAction(.forward) } label: { Label(L10n.Chat.menuForward, sova: InlySymbol.forward) } }
        if row.copyText != nil { Button { onAction(.copy) } label: { Label(L10n.Chat.menuCopy, sova: InlySymbol.copy) } }
        if row.ownStickerEmoji != nil, row.attachmentFile != nil {
            Button { onAction(.keepSticker) } label: { Label(L10n.Chat.stickerOwnKeep, sova: InlySymbol.sticker) }
        }
        if row.canEdit { Button { onAction(.edit) } label: { Label(L10n.Chat.menuEdit, sova: InlySymbol.edit) } }
        // Опрос (C-0070): автор закрывает свой открытый, проголосовавший отзывает свой голос.
        if row.poll?.canClose == true {
            Button { onAction(.closePoll) } label: { Label(L10n.Chat.pollClose, sova: InlySymbol.stop) }
        }
        if row.poll?.canVote == true, row.poll?.options.contains(where: \.mine) == true {
            Button { onAction(.retractVote) } label: { Label(L10n.Chat.pollRetract, sova: InlySymbol.removeItem) }
        }
        if row.canRetry { Button { onAction(.retry) } label: { Label(L10n.Chat.menuRetry, sova: InlySymbol.refresh) } }
        if row.canReport { Button { onAction(.report) } label: { Label(L10n.Chat.menuReport, sova: InlySymbol.errorTriangle) } }
        Button(role: .destructive) { onAction(.delete) } label: { Label(L10n.Chat.menuDelete, sova: InlySymbol.delete) }
    }
}

#if DEBUG
#Preview("Сообщение с меню") {
    VStack {
        ChatMessageView(row: ChatMessageRow(message: ChatPreviewData.messages[0], peerName: String("Anna"), replied: nil)) { _ in }
        ChatMessageView(row: ChatMessageRow(message: ChatPreviewData.messages[1], peerName: String("Anna"),
                                            replied: ChatPreviewData.messages[0])) { _ in }
    }
    .padding()
    .inlyPreviewCanvas()
}
#endif
