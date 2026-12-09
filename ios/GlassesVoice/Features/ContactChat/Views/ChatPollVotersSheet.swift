//
//  ChatPollVotersSheet.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: лист «Голоса» (C-0070): вопрос опроса и по каждому варианту имена проголосовавших; у варианта без
//  голосов — подпись «Пока никто не голосовал».
//  Зачем: в неанонимном опросе видно, кто как голосовал, — лист открывается касанием числа голосов; в анонимном
//  листа нет вовсе (ADR-077 п.4), поэтому имена приходят готовыми из модели экрана.
//  Связи: ChatPollVoters (ContactChatViewModel.pollVoters), ContactChatScreen; кит — InlySheetScaffold, InlyHintText;
//  аналог на Android — ChatPollVotersSheet.kt.
//

import SwiftUI

/// Лист «Голоса»: варианты опроса с именами проголосовавших.
struct ChatPollVotersSheet: View {
    /// Вопрос и варианты с именами.
    let voters: ChatPollVoters
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// Вопрос и варианты с именами.
    var body: some View {
        InlySheetScaffold(title: L10n.Chat.pollVotersTitle, closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            // Вопрос опроса над вариантами: по нему понятно, о чём голоса.
            InlyHintText(text: voters.question)
            VStack(alignment: .leading, spacing: InlySpacing.l) {
                ForEach(voters.options) { option in
                    optionBlock(option)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    /// Вариант с именами: название варианта полужирным, под ним имена по строке.
    private func optionBlock(_ option: ChatPollVoters.Option) -> some View {
        VStack(alignment: .leading, spacing: InlySpacing.xxs) {
            Text(option.text)
                .inlyFont(.subheadlineEmphasized)
                .foregroundStyle(InlyColor.textPrimary)
            if option.names.isEmpty {
                // За вариант никто не голосовал: подпись вместо пустого места.
                InlyHintText(text: L10n.Chat.pollNoVotes)
            } else {
                // Имена по строке на каждого; одинаковые имена — разные строки (нумерация по порядку).
                ForEach(Array(option.names.enumerated()), id: \.offset) { item in
                    Text(item.element)
                        .inlyFont(.footnote)
                        .foregroundStyle(InlyColor.textPrimary)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

#if DEBUG
#Preview("Голоса опроса") {
    ChatPollVotersSheet(voters: ChatPollVoters(
        question: String("Where to?"),
        options: [ChatPollVoters.Option(index: 0, text: String("Sea"), names: [String("Anna"), String("You")]),
                  ChatPollVoters.Option(index: 1, text: String("Mountains"), names: [])]))
}
#endif
