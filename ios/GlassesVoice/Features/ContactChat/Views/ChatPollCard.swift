//
//  ChatPollCard.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: карточка опроса внутри пузыря (C-0070): вопрос, вид опроса («Опрос» / «Анонимный опрос», «Опрос закрыт»),
//  варианты строками — одиночный выбор кружком, несколько ответов квадратиком; при показе итога строка заливается
//  долей и у варианта стоит процент, мой выбор отмечен акцентом; внизу число голосов, касание — список проголосовавших
//  (только в неанонимном опросе).
//  Зачем: итог считают клиенты (ADR-077), голос уходит тихим сервисным сообщением; карточка только показывает готовые
//  числа и отдаёт касания — решения «что можно» приняты в строке ленты. Фон доли — непрозрачный цвет кита (ERR-0114).
//  Связи: ChatPollUi (ChatMessageRow.poll), ContactChatViewModel+Polls (голос, список голосов); рисуется ChatMessageView,
//  пузырь кита — InlyMessageBubble; Android — ChatPollCard.kt.
//

import SwiftUI

/// Карточка опроса в пузыре.
struct ChatPollCard: View {
    /// Опрос строки (готовые числа и права).
    let poll: ChatPollUi
    /// Голос: номера вариантов (пусто — отозвать голос).
    let onVote: ([Int]) -> Void
    /// Касание числа голосов — список проголосовавших.
    let onVoters: () -> Void
    /// После первого изменения выбора лента должна показать выросшую карточку целиком.
    var onShowVoteButton: () -> Void = {}

    /// Отмеченные варианты до «Голосовать»: в опросе с несколькими ответами отмечаются локально.
    @State private var picked: Set<Int> = []

    /// Разделитель подписей карточки: «Анонимный опрос · Опрос закрыт».
    private static let separator = " · "

    /// Вопрос, вид, варианты, «Голосовать» и число голосов.
    var body: some View {
        VStack(alignment: .leading, spacing: InlySpacing.xxs) {
            // Вопрос опроса: полужирным, как заголовок карточки.
            Text(poll.question)
                .inlyFont(.bodyEmphasized)
                .foregroundStyle(InlyColor.textPrimary)
                .lineLimit(3)
                .frame(maxWidth: .infinity, alignment: .leading)
            InlyHintText(text: kindLine)
            ForEach(poll.options) { option in
                optionRow(option)
            }
            // Отмеченные варианты ещё не отправлены: голос уходит кнопкой (C-0070).
            if poll.multi, poll.canVote, picked != mine {
                Button(L10n.Chat.pollVote) { onVote(picked.sorted()) }
                    .buttonStyle(.inlyPrimary(.compact))
            }
            votesRow
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .onAppear { picked = mine }
        .onChange(of: picked) { previous, current in
            guard poll.multi, poll.canVote, previous == mine, current != mine else { return }
            onShowVoteButton()
        }
        // Итог пришёл или голос применился: отмеченное — мой голос из ядра.
        .onChange(of: poll) { _, _ in picked = mine }
        .accessibilityElement(children: .contain)
    }

    /// Мой выбор по опросу из ядра.
    private var mine: Set<Int> { Set(poll.options.filter(\.mine).map(\.index)) }

    /// Вид опроса строкой: «Опрос» или «Анонимный опрос», с пометками «Несколько ответов» и «Опрос закрыт».
    private var kindLine: String {
        // Вид по анонимности: имена проголосовавших видны только в обычном опросе (ADR-077 п.4).
        let kind = poll.anon ? L10n.Chat.pollKindAnon : L10n.Chat.pollKindPublic
        // Пометка множественного — как на Android и десктопе (паритет C-0070).
        let multi = poll.multi ? Self.separator + L10n.Chat.pollMulti : ""
        let closed = poll.closed ? Self.separator + L10n.Chat.pollClosed : ""
        return kind + multi + closed
    }

    /// Строка варианта: отметка выбора, текст и, когда итог показан, процент; фон строки залит долей варианта.
    private func optionRow(_ option: ChatPollUi.Option) -> some View {
        Button {
            tap(option)
        } label: {
            HStack(spacing: InlySpacing.s) {
                mark(selected: picked.contains(option.index))
                Text(option.text)
                    .inlyFont(.footnote)
                    .foregroundStyle(InlyColor.textPrimary)
                    .lineLimit(3)
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if poll.showResults {
                    // Итог варианта: процент; мой выбор — акцентом.
                    Text("\(option.percent)%")
                        .inlyFont(.captionBold)
                        .foregroundStyle(picked.contains(option.index) ? InlyColor.accent : InlyColor.textSecondary)
                }
            }
            .padding(.horizontal, InlySpacing.xs)
            .padding(.vertical, InlySpacing.xs)
            // Доля варианта от проголосовавших — заливкой строки; цвет непрозрачный (ERR-0114).
            .background(alignment: .leading) { shareBar(option) }
            .clipShape(Capsule())
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        // Без `.disabled`: закрытый опрос и опрос без права голоса только не реагируют на касание, но не бледнеют —
        // итог в нём надо читать (как `clickable(enabled = false)` на Android).
        .accessibilityAddTraits(picked.contains(option.index) ? .isSelected : [])
    }

    /// Заливка доли варианта: ширина — от доли проголосовавших; нет итога — пусто.
    @ViewBuilder
    private func shareBar(_ option: ChatPollUi.Option) -> some View {
        if poll.showResults, option.count > 0 {
            GeometryReader { proxy in
                Rectangle()
                    .fill(InlyColor.screenBackground)
                    .frame(width: proxy.size.width * CGFloat(option.count) / CGFloat(max(poll.votersCount, 1)))
            }
        }
    }

    /// Отметка варианта: выбранная залита акцентом, остальные — обводкой вторичного цвета; несколько ответов —
    /// квадратиком, одиночный выбор — кружком.
    private func mark(selected: Bool) -> some View {
        ZStack {
            if selected {
                markShape.fill(InlyColor.accent)
            } else {
                markShape.stroke(InlyColor.textSecondary, lineWidth: InlySize.selectionStroke)
            }
        }
        .frame(width: InlySize.unreadBadge, height: InlySize.unreadBadge)
        .accessibilityHidden(true)
    }

    /// Форма отметки по режиму опроса.
    private var markShape: AnyShape {
        poll.multi ? AnyShape(RoundedRectangle(cornerRadius: InlyRadius.stripe)) : AnyShape(Circle())
    }

    /// Число голосов под вариантами; касание открывает список проголосовавших неанонимного опроса.
    @ViewBuilder
    private var votesRow: some View {
        // Число голосов словами: «Пока никто не голосовал» или «3 голоса».
        let text = poll.votersCount == 0 ? L10n.Chat.pollNoVotes : L10n.Chat.pollVotes(poll.votersCount)
        // Имена видны только в неанонимном опросе с голосами (ADR-077 п.4).
        if poll.anon || poll.votersCount == 0 {
            InlyHintText(text: text, kind: .meta)
        } else {
            Button(action: onVoters) {
                InlyHintText(text: text, kind: .meta)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(.isButton)
        }
    }

    /// Касание варианта: одиночный выбор голосует сразу, несколько — только отмечает.
    private func tap(_ option: ChatPollUi.Option) {
        guard poll.canVote else { return }
        guard poll.multi else {
            onVote([option.index])
            return
        }
        if picked.contains(option.index) {
            picked.remove(option.index)
        } else {
            picked.insert(option.index)
        }
    }
}

#if DEBUG
#Preview("Карточка опроса") {
    let options = [ChatPollUi.Option(index: 0, text: String("Sea"), count: 2, percent: 67, mine: true),
                   ChatPollUi.Option(index: 1, text: String("Mountains"), count: 1, percent: 33, mine: false)]
    VStack(spacing: InlySpacing.s) {
        ChatPollCard(poll: ChatPollUi(question: String("Where to?"), options: options, multi: false, anon: false,
                                      closed: false, votersCount: 3, showResults: true, canVote: true, canClose: false),
                     onVote: { _ in }, onVoters: {})
        ChatPollCard(poll: ChatPollUi(question: String("Where to?"), options: options, multi: true, anon: true,
                                      closed: true, votersCount: 0, showResults: true, canVote: false, canClose: true),
                     onVote: { _ in }, onVoters: {})
    }
    .padding()
    .inlyPreviewCanvas()
}
#endif
