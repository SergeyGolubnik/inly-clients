//
//  ChatScheduleSheet.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: лист «Когда отправить?» — пояснение и быстрые варианты «Сегодня в 21:00» (пока вечер не наступил),
//  «Завтра в 9:00» и «Выбрать дату и время» (день и часы отдельно, от минуты до 30 дней вперёд); выбранное время уходит
//  вызывающему, лист закрывается.
//  Зачем: отложить сообщение — долгое нажатие на «Отправить» (C-0069, ADR-076 п.7); время местное, на сервер уходят
//  секунды Unix, поэтому пояс серверу не нужен (ADR-076 п.10).
//  Связи: ContactChatScreen (долгое нажатие «Отправить»), ChatScheduledListSheet («Изменить время»),
//  ContactChatViewModel.schedulePick; InlySheetScaffold, InlyHintText; аналог на Android — ChatScheduleSheet.kt.
//

import SwiftUI

/// Лист выбора времени отправки: время уходит вызывающему (`onPick`), закрытие ничего не меняет.
struct ChatScheduleSheet: View {
    /// Время выбрано: значение — параметром замыкания, а не из модели после закрытия (ERR-0060).
    let onPick: (Date) -> Void
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// «Сейчас» листа: быстрые варианты считаются от момента открытия.
    @State private var now = Date()
    /// Открыт выбор своей даты и времени.
    @State private var pickingOwn = false
    /// Своё время: час вперёд — между «сегодня» и «завтра».
    @State private var own = Date().addingTimeInterval(60 * 60)

    /// Час быстрого варианта «Сегодня»: вечерняя отправка в 21:00.
    private static let eveningHour = 21
    /// Час, до которого (не включая) вариант «Сегодня в 21:00» предлагается.
    private static let eveningLastHour = 20
    /// Минута, до которой вариант «Сегодня в 21:00» предлагается: сейчас раньше 20:59.
    private static let eveningLastMinute = 59
    /// Час быстрого варианта «Завтра»: утро.
    private static let morningHour = 9
    /// Сервер принимает отложенное не раньше чем через минуту (ADR-076 п.1).
    private static let ownLead: TimeInterval = 60
    /// И не позже 30 дней (ADR-076 п.1).
    private static let ownAheadLimit: TimeInterval = 30 * 24 * 60 * 60

    /// Заголовок, пояснение, быстрые варианты и своё время.
    var body: some View {
        InlySheetScaffold(title: L10n.Chat.scheduleTitle, closeTitle: L10n.Common.actionCancel, onClose: { dismiss() }) {
            VStack(alignment: .leading, spacing: InlySpacing.s) {
                InlyHintText(text: L10n.Chat.scheduleHint)
                VStack(spacing: 0) {
                    if let evening {
                        option(L10n.Chat.scheduleTodayAt(timeText(evening)), date: evening)
                        Divider().padding(.leading, InlySpacing.listRowHorizontal)
                    }
                    option(L10n.Chat.scheduleTomorrowAt(timeText(morning)), date: morning)
                    Divider().padding(.leading, InlySpacing.listRowHorizontal)
                    ownRow
                }
                .inlyCard(.list)
                if pickingOwn { ownPicker }
            }
        }
        .presentationDetents([.medium, .large])
    }

    /// Время «Сегодня в 21:00»; nil — вечер уже наступил (сейчас 20:59 или позже).
    private var evening: Date? {
        let calendar = Calendar.current
        // Сам вечер и момент, после которого его уже не предлагают.
        guard let at = calendar.date(bySettingHour: Self.eveningHour, minute: 0, second: 0, of: now),
              let limit = calendar.date(bySettingHour: Self.eveningLastHour, minute: Self.eveningLastMinute, second: 0, of: now)
        else { return nil }
        return now < limit ? at : nil
    }

    /// Время «Завтра в 9:00».
    private var morning: Date {
        let calendar = Calendar.current
        // Завтрашний день, а в нём — утро.
        let tomorrow = calendar.date(byAdding: .day, value: 1, to: now) ?? now
        return calendar.date(bySettingHour: Self.morningHour, minute: 0, second: 0, of: tomorrow) ?? tomorrow
    }

    /// Границы своего времени: от минуты до 30 дней вперёд (ADR-076 п.1).
    private var ownRange: ClosedRange<Date> {
        now.addingTimeInterval(Self.ownLead)...now.addingTimeInterval(Self.ownAheadLimit)
    }

    /// Строка быстрого варианта: время уходит вызывающему, лист закрывается.
    private func option(_ label: String, date: Date) -> some View {
        Button { pick(date) } label: {
            HStack(spacing: InlySpacing.m) {
                Text(label)
                    .inlyFont(.body)
                    .foregroundStyle(InlyColor.textPrimary)
                Spacer(minLength: InlySpacing.s)
            }
            .frame(maxWidth: .infinity, minHeight: InlySize.minTapHeight, alignment: .leading)
            .padding(.horizontal, InlySpacing.listRowHorizontal)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    /// Строка «Выбрать дату и время»: раскрывает день и часы под собой.
    private var ownRow: some View {
        Button { pickingOwn.toggle() } label: {
            HStack(spacing: InlySpacing.m) {
                Text(L10n.Chat.schedulePick)
                    .inlyFont(.body)
                    .foregroundStyle(InlyColor.accent)
                Spacer(minLength: InlySpacing.s)
                Image(sova: InlySymbol.calendar)
                    .inlyFont(.footnote)
                    .foregroundStyle(InlyColor.accent)
                    .accessibilityHidden(true)
            }
            .frame(maxWidth: .infinity, minHeight: InlySize.minTapHeight, alignment: .leading)
            .padding(.horizontal, InlySpacing.listRowHorizontal)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(.isButton)
    }

    /// Своя дата и время: день и часы в границах и «Отправить» — время уходит вызывающему.
    private var ownPicker: some View {
        VStack(alignment: .leading, spacing: InlySpacing.s) {
            HStack(spacing: InlySpacing.s) {
                DatePicker("", selection: $own, in: ownRange, displayedComponents: .date)
                    .labelsHidden()
                    .accessibilityLabel(L10n.Chat.schedulePick)
                Spacer(minLength: InlySpacing.s)
                DatePicker("", selection: $own, in: ownRange, displayedComponents: .hourAndMinute)
                    .labelsHidden()
                    .accessibilityLabel(L10n.Chat.schedulePick)
            }
            Button(L10n.Chat.scheduleConfirm) { pick(own) }
                .buttonStyle(.inlyPrimary(.wide))
        }
    }

    /// Время быстрого варианта по языку и поясу телефона («21:00», «9:00 PM»).
    private func timeText(_ date: Date) -> String {
        date.formatted(date: .omitted, time: .shortened)
    }

    /// Выбор времени: лист закрывается, время уходит вызывающему.
    private func pick(_ date: Date) {
        onPick(date)
        dismiss()
    }
}

#if DEBUG
#Preview("Отправить позже") {
    ChatScheduleSheet { _ in }
}
#endif
