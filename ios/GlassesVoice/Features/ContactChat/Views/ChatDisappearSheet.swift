//
//  ChatDisappearSheet.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: лист «Исчезающие сообщения» — четыре срока (выкл., 1 день, 7 дней, 30 дней), галочка у текущего;
//  касание отдаёт выбранный срок вызывающему и закрывает лист.
//  Зачем: таймер чата выбирается явно, а не угадывается (C-0068, ADR-075); срок работает только у свежих версий —
//  об этом строка-пояснение.
//  Связи: ContactChatScreen (меню «…»), GroupInfoSheet («Инфо о группе»), DisappearTimer (сроки и подписи),
//  InlySheetScaffold, InlyHintText; аналог на Android — ChatDisappearSheet.kt.
//

import SwiftUI

/// Лист выбора срока исчезающих сообщений: срок уходит вызывающему (`onPick`), закрытие ничего не меняет.
struct ChatDisappearSheet: View {
    /// Текущий срок, секунды; у него в списке галочка.
    let current: Int
    /// Срок выбран: значение — параметром замыкания, а не из модели после закрытия (ERR-0060).
    let onPick: (Int) -> Void
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// Заголовок, пояснение и четыре срока.
    var body: some View {
        InlySheetScaffold(title: L10n.Chat.disappearTitle, closeTitle: L10n.Common.actionCancel, onClose: { dismiss() }) {
            VStack(alignment: .leading, spacing: InlySpacing.s) {
                InlyHintText(text: L10n.Chat.disappearHint)
                VStack(spacing: 0) {
                    ForEach(DisappearTimer.choices, id: \.self) { seconds in
                        if seconds != DisappearTimer.choices.first {
                            Divider().padding(.leading, InlySpacing.m)
                        }
                        row(seconds)
                    }
                }
                .inlyCard(.list)
            }
        }
        .presentationDetents([.medium])
    }

    /// Строка срока: подпись и галочка у текущего.
    private func row(_ seconds: Int) -> some View {
        Button { pick(seconds) } label: {
            HStack(spacing: InlySpacing.m) {
                Text(DisappearTimer.label(seconds))
                    .inlyFont(.body)
                    .foregroundStyle(InlyColor.textPrimary)
                Spacer(minLength: InlySpacing.s)
                if seconds == current {
                    Image(systemName: InlySymbol.checkmark)
                        .foregroundStyle(InlyColor.accent)
                        .accessibilityHidden(true)
                }
            }
            .frame(maxWidth: .infinity, minHeight: InlySize.minTapHeight, alignment: .leading)
            .padding(.horizontal, InlySpacing.listRowHorizontal)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(seconds == current ? .isSelected : [])
    }

    /// Выбор срока: лист закрывается, срок уходит вызывающему.
    private func pick(_ seconds: Int) {
        onPick(seconds)
        dismiss()
    }
}

#if DEBUG
#Preview("Исчезающие сообщения") {
    ChatDisappearSheet(current: DisappearTimer.week) { _ in }
}
#endif
