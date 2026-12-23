//
//  ChatLocationSheet.swift
//  Inly · Чат с контактом
//
//  Что делает: лист отправки геопозиции (C-0118): предпросмотр на карте, разовая точка, срок трансляции, остановка.
//  Зачем: человек видит, что именно уйдёт и кому, до отправки (ADR-105).
//  Связи: ContactChatScreen, ChatGeo, MapKit.
//

import MapKit
import SwiftUI

/// Лист отправки геопозиции.
struct ChatLocationSheet: View {
    /// Имя адресата.
    let name: String
    /// Геопозиция чата.
    let geo: ChatGeo
    /// Срок трансляции.
    @State private var seconds = ChatLocation.durations[0]
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss
    /// Возврат из Настроек: разрешение могло измениться.
    @Environment(\.scenePhase) private var phase
    /// Размер шрифта.
    @Environment(\.dynamicTypeSize) private var typeSize

    /// Адресат, карта и кнопки.
    var body: some View {
        InlySheetScaffold(title: L10n.Chat.locationTitle, closeTitle: L10n.Common.actionCancel, onClose: { dismiss() }) {
            Text(L10n.Chat.arrivalTo(name)).inlyFont(.headline).foregroundStyle(InlyColor.textPrimary)
            if !geo.enabled {
                Text(L10n.Chat.locationDisabled).inlyFont(.body)
            } else if geo.access == .none {
                Text(L10n.Chat.locationDenied).inlyFont(.body)
                ChatLargeButton(title: L10n.Chat.attachOpenSettings) { CameraAccess.openSettings() }
            } else if let fix = geo.fix {
                place(fix)
            } else {
                HStack(spacing: InlySpacing.s) {
                    ProgressView()
                    Text(L10n.Chat.locationSearching).inlyFont(.body)
                }
                .frame(maxWidth: .infinity, minHeight: InlySize.captureMaxHeight)
            }
        }
        .onChange(of: phase) { old, new in
            if new == .active, old != .active { geo.refresh() }
            if new == .background { geo.pause() }
        }
    }

    /// Точка на карте и кнопки отправки.
    @ViewBuilder
    private func place(_ fix: LocationFix) -> some View {
        ChatMap(points: [ChatMapPoint(id: "me", latitude: fix.latitude, longitude: fix.longitude, accuracy: fix.accuracy,
                                      name: L10n.Chat.locationMe)], follows: true)
            .frame(height: InlySize.captureMaxHeight)
            .clipShape(RoundedRectangle(cornerRadius: InlyRadius.card))
        if let accuracy = fix.accuracy { InlyHintText(text: L10n.Chat.locationAccuracy(accuracy)) }
        if geo.access == .approximate {
            Text(L10n.Chat.locationApproximate).inlyFont(.callout).foregroundStyle(InlyColor.warning)
        }
        ChatLargeButton(title: L10n.Chat.locationSend, symbol: InlySymbol.places, primary: true) { Task { await geo.send() } }
            .disabled(geo.sending)
            .accessibilityIdentifier(AccessibilityID.locationSend)
        if geo.running != nil {
            ChatLargeButton(title: L10n.Chat.locationStop, symbol: InlySymbol.stop) { geo.stop() }
        } else {
            liveChoice
        }
    }

    /// Срок трансляции и кнопка начала.
    @ViewBuilder
    private var liveChoice: some View {
        VStack(alignment: .leading, spacing: InlySpacing.xs) {
            Text(L10n.Chat.locationLiveHeader).inlyFont(.headline).foregroundStyle(InlyColor.textPrimary)
            Text(L10n.Chat.locationLiveHint).inlyFont(.callout).foregroundStyle(InlyColor.textSecondary)
        }
        // Сегменты не растут со шрифтом: при самом крупном — список строк.
        if typeSize.isAccessibilitySize {
            durations.pickerStyle(.inline).labelsHidden()
        } else {
            durations.pickerStyle(.segmented)
        }
        ChatLargeButton(title: L10n.Chat.locationStart(Self.label(seconds)), symbol: InlySymbol.location) {
            Task { await geo.start(seconds: seconds) }
        }
        .disabled(geo.sending)
        .accessibilityIdentifier(AccessibilityID.locationStart)
    }

    /// Выбор срока.
    private var durations: some View {
        Picker(L10n.Chat.locationLiveHeader, selection: $seconds) {
            ForEach(ChatLocation.durations, id: \.self) { Text(Self.label($0)).tag($0) }
        }
    }

    /// Срок словами.
    static func label(_ seconds: Int) -> String {
        switch seconds {
        case 900: return L10n.Chat.locationMinutes15
        case 3_600: return L10n.Chat.locationHour1
        default: return L10n.Chat.locationHours8
        }
    }
}
