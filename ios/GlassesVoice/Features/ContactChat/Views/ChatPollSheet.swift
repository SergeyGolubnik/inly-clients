//
//  ChatPollSheet.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: лист «Новый опрос» (C-0070): поле вопроса (до 255 знаков), 2–10 вариантов (до 100 знаков, лишние
//  удаляются крестиком), переключатели «Несколько ответов» и «Анонимный опрос» с пояснением, «Создать опрос» —
//  активна только у годного опроса.
//  Зачем: опрос видят все участники группы, поэтому вопрос и варианты набираются в отдельном листе (ADR-077).
//  Фон листа — непрозрачный фон экрана (ERR-0114); поля появляются, только когда лист уже раскрылся, — клавиатура
//  не всплывает посреди анимации открытия (ТЗ H-0095 п.5).
//  Связи: ContactChatScreen (пункт «Опрос» меню скрепки), ContactChatViewModel+Polls.sendPoll; кит — InlySheetScaffold,
//  InlyTextField, InlyOverlineHeader, InlyHintText; аналог на Android — ChatPollSheet.kt.
//

import SwiftUI

/// Лист «Новый опрос»: вопрос, варианты и режимы уходят вызывающему (`onSend`).
struct ChatPollSheet: View {
    /// Создать опрос: вопрос, варианты, «несколько ответов», «анонимный».
    let onSend: (String, [String], Bool, Bool) -> Void
    /// Закрыть лист без отправки.
    @Environment(\.dismiss) private var dismiss

    /// Вопрос опроса.
    @State private var question = ""
    /// Варианты: два поля сразу, добавляются до десяти.
    @State private var options = ["", ""]
    /// Несколько ответов.
    @State private var multi = false
    /// Анонимный: никто не увидит, кто как голосовал.
    @State private var anon = false
    /// Лист раскрылся: поля создаются только после анимации открытия.
    @State private var ready = false

    /// Сколько лист раскрывается анимацией, мс: поля ввода появляются после неё (как на Android).
    private static let openMillis = 300

    /// Вопрос, варианты, режимы и «Создать опрос» в нижней панели.
    var body: some View {
        InlySheetScaffold(title: L10n.Chat.pollCreateTitle, spacing: InlySpacing.l,
                          closeTitle: L10n.Common.actionCancel, onClose: { dismiss() }) {
            if ready {
                form
            } else {
                // Лист ещё раскрывается: вместо полей — кольцо, фокус не перехватывается анимацией.
                ProgressView()
                    .frame(maxWidth: .infinity)
            }
        } bottomBar: {
            Button(L10n.Chat.pollSend) { send() }
                .buttonStyle(.inlyPrimary(.tall))
                .disabled(!ready || !ChatPoll.isValid(question, options))
                .padding(.horizontal, InlySpacing.screenPadding)
                .padding(.vertical, InlySpacing.s)
                .background(InlyColor.screenBackground)
        }
        .presentationDetents([.large])
        .task {
            // Поля — после того, как лист раскрылся: иначе клавиатура дёргает лист во время анимации.
            try? await Task.sleep(for: .milliseconds(Self.openMillis))
            ready = true
        }
    }

    /// Поля опроса: вопрос, варианты, «Добавить вариант» и режимы.
    private var form: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            InlyTextField(title: L10n.Chat.pollQuestion, text: questionText, prompt: L10n.Chat.pollQuestionHint)
            VStack(alignment: .leading, spacing: InlySpacing.s) {
                InlyOverlineHeader(L10n.Chat.pollOptions)
                ForEach(options.indices, id: \.self) { index in
                    optionRow(index)
                }
                if options.count < ChatPoll.optionsRange.upperBound {
                    Button(L10n.Chat.pollAddOption) { options.append("") }
                        .buttonStyle(.inlyQuiet)
                }
            }
            Toggle(L10n.Chat.pollMulti, isOn: $multi)
                .tint(InlyColor.accent)
            Toggle(isOn: $anon) {
                VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                    Text(L10n.Chat.pollAnon)
                        .inlyFont(.body)
                        .foregroundStyle(InlyColor.textPrimary)
                    InlyHintText(text: L10n.Chat.pollAnonHint)
                }
            }
            .tint(InlyColor.accent)
        }
    }

    /// Поле варианта `index`: крестик удаления — только когда вариантов больше двух.
    private func optionRow(_ index: Int) -> some View {
        HStack(spacing: InlySpacing.s) {
            InlyTextField(title: L10n.Chat.pollOptionHint(index + 1), text: optionText(index),
                          prompt: L10n.Chat.pollOptionHint(index + 1))
            if options.count > ChatPoll.optionsRange.lowerBound {
                // Крестик: вариант убирается из опроса, но меньше двух их не остаётся.
                InlyIconButton(symbol: InlySymbol.removeItem, accessibilityLabel: L10n.Chat.menuDelete, style: .muted) {
                    options.remove(at: index)
                }
            }
        }
    }

    /// Вопрос не длиннее предела (255 знаков, groups.md § «Опросы»).
    private var questionText: Binding<String> {
        Binding(get: { question }, set: { question = String($0.prefix(ChatPoll.maxQuestion)) })
    }

    /// Текст варианта `index` не длиннее предела (100 знаков).
    private func optionText(_ index: Int) -> Binding<String> {
        Binding(get: { index < options.count ? options[index] : "" },
                set: { value in
                    guard index < options.count else { return }
                    options[index] = String(value.prefix(ChatPoll.maxOption))
                })
    }

    /// «Создать опрос»: вопрос и варианты без лишних пробелов уходят вызывающему, лист закрывается.
    private func send() {
        // Пустые варианты в опрос не попадают.
        let clean = options.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        guard ChatPoll.isValid(question, clean) else { return }
        onSend(question.trimmingCharacters(in: .whitespacesAndNewlines), clean, multi, anon)
        dismiss()
    }
}

#if DEBUG
#Preview("Новый опрос") {
    ChatPollSheet { _, _, _, _ in }
}
#endif
