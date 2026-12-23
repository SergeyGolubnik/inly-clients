//
//  ChatCalendarForm.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: форма события или дня рождения с личным напоминанием.
//  Зачем: дата рождения выбирается без года и пояса, разрешение на уведомления спрашиваем только при выборе напоминания.
//  Связи: ChatCalendarSheet, EventDraft, CalendarText.
//

import SwiftUI

/// Новое событие или правка.
struct ChatCalendarForm: View {
    /// Поля формы.
    @State var draft: EventDraft
    /// То же событие сейчас: его версия могла вырасти.
    let current: CalendarEvent?
    /// Сохранённый выбор напоминания.
    let reminder: CalendarReminder?
    /// Уведомления разрешены.
    let isAllowed: () async -> Bool
    /// Системный запрос разрешения.
    let askPermission: () async -> Void
    /// Итог формы.
    let onSave: (CalendarEvent, CalendarChange?, CalendarReminder?) -> Void
    /// Вернуться к списку без сохранения.
    let onCancel: () -> Void
    /// Выбор напоминания применяется вместе с событием.
    @State private var chosen: CalendarReminder?
    /// Состояние разрешения для пояснения.
    @State private var allowed = true
    /// На крупном шрифте значение встаёт под подпись.
    @Environment(\.dynamicTypeSize) private var typeSize

    /// Вид события, название, дата и напоминание.
    var body: some View {
        let saved = draft.save(current: current)
        InlySheetScaffold(title: draft.source == nil ? L10n.Chat.calendarAdd : L10n.Chat.calendarEdit, spacing: InlySpacing.l,
                          closeTitle: L10n.Common.actionCancel, onClose: onCancel) {
            if draft.source == nil { kind }
            TextField(draft.isBirthday ? L10n.Chat.calendarBirthdayHint : L10n.Chat.calendarEventHint, text: $draft.title)
                .inlyFont(.body)
                .padding(InlySpacing.m)
                .background(InlyColor.surfaceCard, in: RoundedRectangle(cornerRadius: InlyRadius.banner))
                .submitLabel(.done)
                .accessibilityIdentifier(AccessibilityID.calendarName)
            if draft.title.trimmingCharacters(in: .whitespacesAndNewlines).utf16.count > CalendarChange.maxTitle {
                InlyHintText(text: L10n.Chat.shoppingLimit(CalendarChange.maxTitle))
            }
            if draft.isBirthday { birthday } else { moment }
            reminders
        } bottomBar: {
            Button(L10n.Groups.actionSave) {
                if let saved { onSave(saved.event, saved.change, chosen) }
            }
            .buttonStyle(.inlyPrimary(.wide))
            .disabled(saved == nil || saved?.change == nil && chosen == reminder)
            .accessibilityIdentifier(AccessibilityID.calendarSave)
            .padding(.horizontal, InlySpacing.listRowHorizontal)
            .padding(.vertical, InlySpacing.s)
            .background(InlyColor.screenBackground)
        }
        .onAppear { chosen = reminder }
        .task { allowed = await isAllowed() }
    }

    /// Вид выбирается только у нового события.
    private var kind: some View {
        Picker(L10n.Chat.calendarEvent, selection: $draft.isBirthday) {
            Text(L10n.Chat.calendarEvent).tag(false)
            Text(L10n.Chat.calendarBirthday).tag(true)
        }
        .pickerStyle(.segmented)
        .onChange(of: draft.isBirthday) { _, on in
            guard on, draft.birthday == nil else { return }
            let today = CalendarDay(Date(), zone: .current)
            draft.birthday = BirthDate(month: today.month, day: today.day)
        }
    }

    /// Дата и время начала в поясе телефона.
    private var moment: some View {
        VStack(alignment: .leading, spacing: InlySpacing.s) {
            VStack(spacing: InlySpacing.s) {
                DatePicker(L10n.Chat.calendarDate, selection: $draft.start, in: range, displayedComponents: .date)
                Divider()
                DatePicker(L10n.Chat.calendarTime, selection: $draft.start, in: range, displayedComponents: .hourAndMinute)
            }
            .inlyFont(.body)
            .environment(\.timeZone, .current)
            .padding(InlySpacing.m)
            .inlyCard(.list)
            InlyHintText(text: L10n.Chat.calendarZone(TimeZone.current.localizedName(for: .generic, locale: .current) ?? TimeZone.current.identifier))
        }
    }

    /// Пределы контракта.
    private var range: ClosedRange<Date> {
        Date(timeIntervalSince1970: 1)...Date(timeIntervalSince1970: TimeInterval(CalendarChange.moments.upperBound))
    }

    /// День и месяц отдельно от года: год по желанию, 29 февраля доступно всегда.
    private var birthday: some View {
        let date = draft.birthday ?? BirthDate(month: 1, day: 1)
        return VStack(alignment: .leading, spacing: InlySpacing.s) {
            VStack(spacing: InlySpacing.s) {
                choice(L10n.Chat.calendarMonth, value: date.month, options: Array(1...12), label: { CalendarText.months()[$0 - 1] },
                       set: { pick(day: date.day, month: $0, year: date.year) })
                Divider()
                choice(L10n.Chat.calendarDay, value: date.day,
                       options: Array(1...CalendarDay.length(year: date.year ?? 2000, month: date.month)), label: { "\($0)" },
                       set: { pick(day: $0, month: date.month, year: date.year) })
                Divider()
                choice(L10n.Chat.calendarBirthYear, value: date.year ?? 0, options: [0] + years.reversed(),
                       label: { $0 == 0 ? L10n.Chat.calendarNoYear : String($0) },
                       set: { pick(day: date.day, month: date.month, year: $0 == 0 ? nil : $0) })
            }
            .padding(InlySpacing.m)
            .inlyCard(.list)
            if date.isLeapDay { InlyHintText(text: L10n.Chat.calendarLeap) }
        }
    }

    /// Годы рождения до текущего.
    private var years: ClosedRange<Int> { BirthDate.years.lowerBound...max(BirthDate.years.lowerBound, CalendarDay(Date(), zone: .current).year) }

    /// День за концом месяца становится последним днём.
    private func pick(day: Int, month: Int, year: Int?) {
        draft.birthday = BirthDate(month: month, day: min(day, CalendarDay.length(year: year ?? 2000, month: month)), year: year)
    }

    /// Строка с выбором числа из списка.
    private func choice(_ title: String, value: Int, options: [Int], label: @escaping (Int) -> String,
                        set: @escaping (Int) -> Void) -> some View {
        let layout = typeSize.isAccessibilitySize ? AnyLayout(VStackLayout(alignment: .leading, spacing: InlySpacing.xs))
            : AnyLayout(HStackLayout(spacing: InlySpacing.s))
        return layout {
            Text(title).inlyFont(.body).frame(maxWidth: .infinity, alignment: .leading)
            Picker(title, selection: Binding(get: { value }, set: set)) {
                ForEach(options, id: \.self) { Text(label($0)).tag($0) }
            }
            .pickerStyle(.menu)
            .fixedSize()
        }
    }

    /// Личное напоминание. Час до дня рождения не предлагаем.
    private var reminders: some View {
        VStack(alignment: .leading, spacing: InlySpacing.s) {
            InlyOverlineHeader(L10n.Chat.calendarReminder)
            Picker(L10n.Chat.calendarReminder, selection: $chosen) {
                ForEach([nil] + CalendarReminder.allCases.filter { !draft.isBirthday || $0 != .hour }, id: \.self) { option in
                    Text(CalendarText.reminder(option, isBirthday: draft.isBirthday)).tag(option)
                }
            }
            .pickerStyle(.menu)
            .accessibilityIdentifier(AccessibilityID.calendarReminder)
            if chosen != nil {
                InlyHintText(text: L10n.Chat.calendarReminderHint)
                if !allowed { InlyHintText(text: L10n.Chat.calendarReminderOff) }
            }
        }
        .onChange(of: draft.isBirthday) { _, on in if on, chosen == .hour { chosen = .start } }
        .onChange(of: chosen) { _, value in
            guard value != nil, !allowed else { return }
            Task {
                await askPermission()
                allowed = await isAllowed()
            }
        }
    }
}

#if DEBUG
#Preview("Новое событие") {
    ChatCalendarForm(draft: EventDraft(now: Date(), zone: .current), current: nil, reminder: nil,
                     isAllowed: { true }, askPermission: {}, onSave: { _, _, _ in }, onCancel: {})
}
#endif
