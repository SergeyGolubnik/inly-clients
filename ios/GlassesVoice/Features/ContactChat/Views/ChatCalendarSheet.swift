//
//  ChatCalendarSheet.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: показывает предстоящие и прошедшие события группы, открывает форму и подтверждает удаление.
//  Зачем: неотправленные изменения и новые участники заметны сразу, форма не теряется при обновлении списка.
//  Связи: ContactChatScreen, ContactChatViewModel+Calendar, ChatCalendarForm, InlySheetScaffold (C-0115).
//

import SwiftUI

/// Календарь в меню группы.
struct ChatCalendarSheet: View {
    /// Модель чата: события, отправка и напоминания.
    let model: ContactChatViewModel
    /// Закрытие листа.
    @Environment(\.dismiss) private var dismiss
    /// Возврат в приложение: пояс и день могли смениться.
    @Environment(\.scenePhase) private var scenePhase
    /// Момент, по которому делим события на предстоящие и прошедшие.
    @State private var now = Date()
    /// Незаконченная форма; nil — открыт список.
    @State private var draft: EventDraft?
    /// Событие, которое спрашиваем удалить.
    @State private var removal: CalendarEvent?
    /// Предотвращает повторный запуск ручной отправки.
    @State private var busy = false

    /// Список или форма. Форма исчезнувшего события закрывается: его удалили на другом устройстве.
    var body: some View {
        let calendar = model.calendar
        let current = calendar.events.first { $0.id == draft?.source?.id }
        Group {
            if let form = draft, form.source == nil || current != nil {
                ChatCalendarForm(draft: form, current: current, reminder: form.source.flatMap { model.reminder(for: $0.id) },
                                 isAllowed: { await model.reminders?.isAllowed() ?? false },
                                 askPermission: { await model.askNotifications?() },
                                 onSave: { event, change, reminder in
                                     draft = nil
                                     Task { await model.saveEvent(event, change: change, reminder: reminder) }
                                 },
                                 onCancel: { draft = nil })
            } else {
                list(calendar)
            }
        }
        .presentationDetents([.large])
        .onChange(of: scenePhase) { _, phase in if phase == .active { now = Date() } }
        .onChange(of: current == nil) { _, gone in if gone, draft?.source != nil { draft = nil } }
    }

    /// Разделы событий, пояснения и кнопка добавления.
    private func list(_ calendar: GroupCalendar) -> some View {
        let zone = TimeZone.current
        let today = CalendarDay(now, zone: zone)
        return InlySheetScaffold(title: L10n.Chat.calendarTitle, spacing: InlySpacing.l,
                                 closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            if calendar.events.isEmpty {
                InlyEmptyState(title: L10n.Chat.calendarTitle, subtitle: L10n.Chat.calendarEmpty) { EmptyView() }
            } else {
                section(L10n.Chat.calendarUpcoming, calendar.upcoming(zone: zone, today: today), zone, today)
                section(L10n.Chat.calendarPast, calendar.past(zone: zone, today: today), zone, today)
            }
            if model.disappearTimer > 0 {
                InlyHintText(text: L10n.Chat.calendarTimer)
                    .padding(.horizontal, InlySpacing.listRowHorizontal)
            }
        } bottomBar: {
            VStack(spacing: InlySpacing.s) {
                if calendar.pending { syncStatus(calendar) }
                if !model.missingEvents.isEmpty { share }
                Button(L10n.Chat.calendarAdd) { draft = EventDraft(now: Date(), zone: .current) }
                    .buttonStyle(.inlyPrimary(.wide))
                    .accessibilityIdentifier(AccessibilityID.calendarAdd)
            }
            .padding(.horizontal, InlySpacing.listRowHorizontal)
            .padding(.vertical, InlySpacing.s)
            .background(InlyColor.screenBackground)
        }
        .confirmationDialog(L10n.Chat.calendarRemove, isPresented: removing, titleVisibility: .visible, presenting: removal) { event in
            Button(L10n.Common.actionDelete, role: .destructive) { Task { await model.removeEvent(event) } }
            Button(L10n.Common.actionCancel, role: .cancel) {}
        } message: { event in
            Text(event.title)
        }
    }

    /// Вопрос об удалении для всех участников.
    private var removing: Binding<Bool> {
        Binding(get: { removal != nil }, set: { if !$0 { removal = nil } })
    }

    /// Непустой раздел.
    @ViewBuilder
    private func section(_ title: String, _ events: [CalendarEvent], _ zone: TimeZone, _ today: CalendarDay) -> some View {
        if !events.isEmpty {
            VStack(alignment: .leading, spacing: InlySpacing.s) {
                InlyOverlineHeader(title)
                    .padding(.horizontal, InlySpacing.listRowHorizontal)
                VStack(spacing: 0) {
                    ForEach(events) { event in
                        if event.id != events.first?.id { Divider().padding(.leading, InlySpacing.listRowHorizontal) }
                        row(event, CalendarText.details(event, zone: zone, today: today))
                    }
                }
                .inlyCard(.list)
            }
        }
    }

    /// Касание строки открывает правку, удаление — отдельной кнопкой.
    private func row(_ event: CalendarEvent, _ details: String) -> some View {
        HStack(spacing: InlySpacing.s) {
            Button { draft = EventDraft(event, now: Date()) } label: {
                VStack(alignment: .leading, spacing: InlySpacing.xxs) {
                    Text(event.title)
                        .inlyFont(.body)
                        .foregroundStyle(InlyColor.textPrimary)
                    HStack(spacing: InlySpacing.xs) {
                        InlyHintText(text: details)
                        if model.reminder(for: event.id) != nil {
                            Image(sova: InlySymbol.reminder)
                                .inlyFont(.footnote)
                                .foregroundStyle(InlyColor.textSecondary)
                                .accessibilityLabel(L10n.Chat.calendarPrivate)
                        }
                    }
                }
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, minHeight: InlySize.minTapHeight, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityHint(L10n.Chat.calendarEdit)
            InlyIconButton(symbol: InlySymbol.delete, accessibilityLabel: L10n.Common.actionDelete + ": " + event.title) {
                removal = event
            }
        }
        .padding(.horizontal, InlySpacing.listRowHorizontal)
        .padding(.vertical, InlySpacing.xs)
    }

    /// Очередь видна и после удаления последнего события.
    private func syncStatus(_ calendar: GroupCalendar) -> some View {
        HStack(spacing: InlySpacing.s) {
            InlyHintText(text: calendar.failedIDs.isEmpty ? L10n.Chat.shoppingSending : L10n.Chat.shoppingPending)
            if !calendar.failedIDs.isEmpty {
                Spacer(minLength: 0)
                Button(L10n.Communication.actionRetry) { run(model.retryCalendar) }
                    .buttonStyle(.inlyQuiet)
                    .disabled(busy)
            }
        }
    }

    /// Новые участники не видят прежние события: сервер старую переписку им не отдаёт.
    private var share: some View {
        VStack(spacing: InlySpacing.xxs) {
            InlyHintText(text: L10n.Chat.calendarShareHint)
            Button(L10n.Chat.calendarShare) { run(model.shareEvents) }
                .buttonStyle(.inlyQuiet)
                .disabled(busy)
        }
    }

    /// Одно действие за раз.
    private func run(_ action: @escaping () async -> Void) {
        busy = true
        Task {
            await action()
            busy = false
        }
    }
}

#if DEBUG
#Preview("Календарь") {
    ChatCalendarSheet(model: ContactChatViewModel(container: .preview(), contactID: CommunicationPreviewData.anna.id))
}
#endif
