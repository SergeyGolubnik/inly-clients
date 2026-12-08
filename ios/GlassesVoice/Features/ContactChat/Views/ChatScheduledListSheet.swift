//
//  ChatScheduledListSheet.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: лист «Отложенные сообщения» — строки отложенных: начало текста (1–2 строки) и «Отправится 9 дек.,
//  21:00»; у строки меню из трёх действий: «Отправить сейчас», «Изменить время» (лист времени поверх списка), «Удалить».
//  Пустой список — лист закрывается сам.
//  Зачем: отложенные не стоят в ленте (ADR-076 п.7), поэтому единственное место, где их видно и можно поправить, — этот
//  список; удаление до отправки — прежнее «удалить у всех», собеседник ничего не узнает (ADR-076 п.5).
//  Связи: ContactChatScreen (плашка «Запланировано»), ContactChatViewModel (sendScheduledNow, schedulePick, deleteScheduled),
//  ChatScheduleSheet; InlySheetScaffold, InlyIconButton; аналог на Android — ChatScheduledSheet.kt.
//

import SwiftUI

/// Строка списка отложенных: id сообщения, начало текста и время отправки.
struct ChatScheduledRow: Identifiable, Equatable {
    /// Id сообщения на сервере.
    let id: String
    /// Текст (у вложения без подписи — его вид).
    let text: String
    /// Когда уйдёт.
    let deliverAt: Date
}

/// Лист отложенных сообщений чата.
struct ChatScheduledListSheet: View {
    /// Отложенные по возрастанию времени отправки: читаются в теле листа, поэтому список обновляется после действий
    /// и закрывается, когда опустел.
    let rows: () -> [ChatScheduledRow]
    /// «Отправить сейчас».
    let onSendNow: (String) -> Void
    /// «Изменить время»: id и выбранное время.
    let onChangeTime: (String, Date) -> Void
    /// «Удалить» до отправки.
    let onDelete: (String) -> Void
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss
    /// Отложенное, которому меняем время: лист времени поверх списка.
    @State private var changingID: String?

    /// Список строк с меню действий.
    var body: some View {
        InlySheetScaffold(title: L10n.Chat.scheduledTitle, closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            VStack(spacing: 0) {
                ForEach(items) { row in
                    if row.id != items.first?.id {
                        Divider().padding(.leading, InlySpacing.listRowHorizontal)
                    }
                    rowView(row)
                }
            }
            .inlyCard(.list)
        }
        .presentationDetents([.medium, .large])
        // Список опустел (отправили или удалили всё) — лист закрывается сам, как на Android.
        .onChange(of: items.isEmpty, initial: true) { _, empty in if empty { dismiss() } }
        .sheet(isPresented: changingTimeShown) {
            ChatScheduleSheet { date in
                if let id = changingID { onChangeTime(id, date) }
                changingID = nil
            }
        }
    }

    /// Строки на момент отрисовки.
    private var items: [ChatScheduledRow] { rows() }

    /// Строка отложенного: значок, текст, «Отправится …» и меню действий.
    private func rowView(_ row: ChatScheduledRow) -> some View {
        HStack(spacing: InlySpacing.s) {
            Image(sova: InlySymbol.calendar)
                .inlyFont(.footnote)
                .foregroundStyle(InlyColor.accent)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                Text(row.text)
                    .inlyFont(.body)
                    .foregroundStyle(InlyColor.textPrimary)
                    .lineLimit(2)
                Text(L10n.Chat.scheduledAt(Self.stamp(row.deliverAt)))
                    .inlyFont(.caption)
                    .foregroundStyle(InlyColor.textSecondary)
                    .lineLimit(1)
            }
            Spacer(minLength: InlySpacing.xs)
            menu(row)
        }
        .padding(.horizontal, InlySpacing.listRowHorizontal)
        .padding(.vertical, InlySpacing.xs)
        .frame(minHeight: InlySize.minTapHeight)
    }

    /// Меню строки: «Отправить сейчас», «Изменить время», «Удалить» (ADR-076 п.7).
    private func menu(_ row: ChatScheduledRow) -> some View {
        Menu {
            Button { onSendNow(row.id) } label: { Label(L10n.Chat.scheduledSendNow, sova: InlySymbol.send) }
            Button { changingID = row.id } label: { Label(L10n.Chat.scheduledChangeTime, sova: InlySymbol.calendar) }
            Button(role: .destructive) { onDelete(row.id) } label: { Label(L10n.Chat.scheduledDelete, sova: InlySymbol.delete) }
        } label: {
            Image(sova: InlySymbol.more)
                .inlyFont(.headline)
                .foregroundStyle(InlyColor.textSecondary)
                .frame(minWidth: InlySize.minTapHeight, minHeight: InlySize.minTapHeight)
        }
        .accessibilityLabel(L10n.Chat.menuMore)
    }

    /// Лист времени для «Изменить время» показан.
    private var changingTimeShown: Binding<Bool> {
        Binding(get: { changingID != nil }, set: { shown in if !shown { changingID = nil } })
    }

    /// «9 дек., 21:00»: дата и время отправки по языку и поясу телефона.
    static func stamp(_ date: Date) -> String {
        date.formatted(.dateTime.day().month(.abbreviated).hour().minute())
    }
}

#if DEBUG
#Preview("Запланированные") {
    // Два отложенных: образец списка.
    let rows = [ChatScheduledRow(id: "m1", text: String("Happy birthday!"), deliverAt: Date().addingTimeInterval(3_600)),
                ChatScheduledRow(id: "m2", text: String("Call me in the morning"), deliverAt: Date().addingTimeInterval(7_200))]
    ChatScheduledListSheet(rows: { rows }, onSendNow: { _ in }, onChangeTime: { _, _ in }, onDelete: { _ in })
}
#endif
