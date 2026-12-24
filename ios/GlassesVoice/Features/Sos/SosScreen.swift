//
//  SosScreen.swift
//  Inly · SOS
//
//  Что делает: экран SOS близким (C-0117): кнопка удержания, отсчёт с отменой, доставка каждому, отбой и выбор людей.
//  Зачем: в беде на экране одно действие и честный ответ, дошло ли сообщение (ADR-108).
//  Связи: SosService, SosHoldButton; открывают CommunicationScreen и SettingsScreen; на Android — SosScreen.kt.
//

import SwiftUI

/// Экран SOS. Закрытие не останавливает ни отсчёт, ни отправку.
struct SosScreen: View {
    /// SOS этого телефона.
    let sos: SosService
    /// Контакты и их имена.
    let communication: CommunicationService
    /// Закрыть.
    @Environment(\.dismiss) private var dismiss
    /// Разрешение могли поменять в Настройках iPhone.
    @Environment(\.scenePhase) private var scenePhase
    /// Открыт выбор людей.
    @State private var isEditing = false
    /// Разрешение геопозиции.
    @State private var access = LocationAccess.unknown

    /// Одно состояние за раз.
    var body: some View {
        InlySheetScaffold(title: picks ? L10n.Sos.edit : L10n.Sos.title, spacing: InlySpacing.l,
                          closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            if let seconds = sos.secondsLeft {
                countdown(seconds)
            } else if let alert = sos.saved.alert {
                status(alert)
            } else if picks {
                choices
            } else {
                ready
            }
        }
        .onAppear { access = sos.source.access() }
        .onChange(of: scenePhase) { _, _ in access = sos.source.access() }
    }

    /// Пока идёт отсчёт или SOS, выбор людей ничего не меняет и только мешает.
    private var picks: Bool { !sos.isActive && sos.saved.alert == nil && (isEditing || sos.people.isEmpty) }

    /// Имя контакта на этом iPhone.
    private func name(_ id: String) -> String { communication.store.label(for: id) ?? L10n.Communication.contactUnnamed }

    /// Крупный текст по центру.
    private func centered(_ text: String, _ font: InlyTextStyle = .headline) -> some View {
        Text(text)
            .inlyFont(font)
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity)
    }

    /// Обычная строка.
    private func line(_ text: String, _ color: Color = InlyColor.textPrimary) -> some View {
        Text(text).inlyFont(.body).foregroundStyle(color).fixedSize(horizontal: false, vertical: true)
    }

    /// Кнопка и то, что она сделает.
    @ViewBuilder
    private var ready: some View {
        centered(L10n.Sos.to(sos.people.map(name).joined(separator: ", ")))
        SosHoldButton { sos.arm(seconds: SosService.countdown) } onAccessible: { sos.arm(seconds: SosService.countdownAccessible) }
            .frame(maxWidth: .infinity)
        centered(L10n.Sos.hold)
        if isPlaceDenied { line(L10n.Sos.placeDenied, InlyColor.warning) }
        line(L10n.Sos.services)
        ChatLargeButton(title: L10n.Sos.edit, symbol: InlySymbol.edit) { isEditing = true }
    }

    /// Отсчёт: крупная отмена, ничего ещё не ушло.
    @ViewBuilder
    private func countdown(_ seconds: Int) -> some View {
        centered(L10n.Sos.countdown(seconds), .pageTitle)
            .accessibilityAddTraits(.isHeader)
            .onChange(of: seconds, initial: true) { _, left in
                AccessibilityNotification.Announcement(L10n.Sos.countdown(left)).post()
            }
        centered(L10n.Sos.nothingSent, .body)
        ChatLargeButton(title: L10n.Common.actionCancel, symbol: InlySymbol.close, primary: true) { sos.disarm() }
            .accessibilityIdentifier(AccessibilityID.sosCancel)
    }

    /// Доставка каждому и отбой.
    @ViewBuilder
    private func status(_ alert: SavedSosAlert) -> some View {
        let rows = sos.rows
        let title = SosTitle.text(rows.map(\.status), ended: alert.ended)
        Text(title)
            .inlyFont(.pageTitle)
            .fixedSize(horizontal: false, vertical: true)
            .accessibilityAddTraits(.isHeader)
            .onChange(of: title) { _, text in AccessibilityNotification.Announcement(text).post() }
        if alert.ended { line(L10n.Sos.endedHint) }
        if rows.contains(where: { $0.status == .waiting }) { line(L10n.Sos.offlineHint, InlyColor.warning) }
        VStack(alignment: .leading, spacing: InlySpacing.m) {
            ForEach(rows, id: \.contactID) { row in
                VStack(alignment: .leading, spacing: InlySpacing.xxs) {
                    Text(name(row.contactID)).inlyFont(.headline)
                    line(SosTitle.text(row.status), row.status == .waiting || row.status == .failed ? InlyColor.warning : InlyColor.textSecondary)
                }
                .accessibilityElement(children: .combine)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .inlyCard()
        if !alert.ended, let place = SosTitle.text(sos.place) { line(place) }
        if rows.contains(where: { $0.status == .waiting || $0.status == .failed }) {
            ChatLargeButton(title: L10n.Communication.actionRetry, symbol: InlySymbol.refresh) { sos.retry() }
        }
        if alert.ended {
            ChatLargeButton(title: L10n.Common.actionDone, primary: true) {
                sos.finish()
                dismiss()
            }
        } else {
            ChatLargeButton(title: L10n.Sos.safe, symbol: InlySymbol.checkmark, primary: true) { sos.standDown() }
                .accessibilityIdentifier(AccessibilityID.sosSafe)
            line(L10n.Sos.services)
        }
    }

    /// Выбор людей, точка и честное описание звука.
    @ViewBuilder
    private var choices: some View {
        let contacts = communication.contacts.filter { !$0.blocked && !$0.deleted }
        let chosen = Set(sos.people)
        line(contacts.isEmpty ? L10n.Sos.noContacts : L10n.Sos.empty(SosService.maxPeople))
        if !contacts.isEmpty {
            VStack(spacing: InlySpacing.m) {
                ForEach(contacts, id: \.id) { contact in
                    Toggle(name(contact.id), isOn: Binding(get: { chosen.contains(contact.id) }, set: { chosen in
                        // Первый выбор не уводит с экрана: дальше выбирают второго и точку, выход — «Готово».
                        isEditing = true
                        sos.choose(contact.id, chosen)
                    }))
                        .disabled(!chosen.contains(contact.id) && chosen.count >= SosService.maxPeople)
                }
            }
            .inlyFont(.body)
            .inlyCard()
        }
        VStack(alignment: .leading, spacing: InlySpacing.s) {
            Toggle(L10n.Sos.place, isOn: Binding(get: { sos.saved.place || sos.isLive }, set: setPlace)).inlyFont(.body)
                // Трансляция из Настроек уже включает точку.
                .disabled(sos.isLive)
            InlyHintText(text: sos.isLive ? L10n.Sos.liveHint : L10n.Sos.placeHint)
            if isPlaceDenied { line(L10n.Sos.placeDenied, InlyColor.warning) }
        }
        .inlyCard()
        InlyHintText(text: L10n.Sos.sound)
        InlyHintText(text: L10n.Sos.services)
        if !chosen.isEmpty {
            ChatLargeButton(title: L10n.Common.actionDone, primary: true) { isEditing = false }
        }
    }

    /// Точка нужна, но разрешения нет.
    private var isPlaceDenied: Bool { (sos.saved.place || sos.isLive) && access == .none }

    /// Разрешение спрашиваем заранее: в беде системный вопрос помешает.
    private func setPlace(_ enabled: Bool) {
        sos.setWithPlace(enabled)
        if enabled { Task { access = await sos.source.request() } }
    }
}

/// Подписи состояний.
enum SosTitle {
    /// Заголовок не обещает больше, чем подтвердил сервер.
    static func text(_ rows: [SosStatus], ended: Bool) -> String {
        if ended { return L10n.Sos.ended }
        let sent = rows.filter(\.arrived).count
        if sent == rows.count { return L10n.Sos.stateSent }
        if sent == 0, rows.contains(.waiting) { return L10n.Sos.stateOffline }
        if rows.contains(.sending) { return L10n.Sos.stateSending }
        return sent == 0 ? L10n.Sos.stateFailed : L10n.Sos.statePartial
    }

    /// Доставка одному человеку.
    static func text(_ status: SosStatus) -> String {
        switch status {
        case .sending: return L10n.Sos.statusSending
        case .waiting: return L10n.Sos.statusWaiting
        case .failed: return L10n.Sos.statusFailed
        case .sent: return L10n.Sos.statusSent
        case .delivered: return L10n.Sos.statusDelivered
        case .read: return L10n.Sos.statusRead
        case .gone: return L10n.Sos.statusGone
        }
    }

    /// Точка; не прикладываем — nil.
    static func text(_ place: SosPlace) -> String? {
        switch place {
        case .none: return nil
        case .searching: return L10n.Sos.placeSearching
        case .added: return L10n.Sos.placeAdded
        case .live: return L10n.Sos.placeLive
        case .missing: return L10n.Sos.placeMissing
        }
    }
}

#if DEBUG
#Preview("SOS") {
    let container = AppContainer.preview()
    return SosScreen(sos: container.sos, communication: container.communication)
}
#endif
