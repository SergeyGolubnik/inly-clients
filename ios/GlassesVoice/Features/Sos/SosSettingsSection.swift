//
//  SosSettingsSection.swift
//  Inly · Экраны · SOS
//
//  Что делает: блок SOS в Настройках: вход в «SOS близким», кнопка в «Чатах» и трансляция местоположения.
//  Зачем: всё про SOS в одном месте; мешающую кнопку убирают, не теряя выбранных людей.
//  Связи: SosService, SettingsScreen; на Android — SosSettingsBlock.kt.
//

import SwiftUI

/// Блок SOS.
struct SosSettingsSection: View {
    /// SOS этого телефона.
    let sos: SosService
    /// Открыть экран «SOS близким».
    let onOpen: () -> Void
    /// Разрешение могли поменять в Настройках iPhone.
    @Environment(\.scenePhase) private var scenePhase
    /// Разрешение геопозиции.
    @State private var access = LocationAccess.unknown

    /// Вход и два выключателя, каждый со своей подсказкой.
    var body: some View {
        // Никто не выбран — SOS слать некому, и настраивать пока нечего.
        let isEmpty = sos.people.isEmpty
        Section {
            VStack(alignment: .leading, spacing: InlySpacing.xxs) {
                Button(action: onOpen) { Label(L10n.Sos.open, sova: InlySymbol.errorTriangle) }
                    .accessibilityIdentifier(AccessibilityID.sosOpen)
                InlyHintText(text: L10n.Sos.openHint)
            }
            hinted(L10n.Sos.button, L10n.Sos.buttonHint, Binding(get: { sos.showsButton }, set: sos.setButton))
                .disabled(isEmpty)
            hinted(L10n.Sos.live, L10n.Sos.liveHint, Binding(get: { sos.isLive }, set: setLive))
                .disabled(isEmpty)
            if sos.isLive, access == .none { InlyStatusText(text: L10n.Sos.placeDenied, kind: .warning) }
        }
        .onAppear { access = sos.source.access() }
        .onChange(of: scenePhase) { _, _ in access = sos.source.access() }
    }

    /// Переключатель с подсказкой прямо под ним.
    private func hinted(_ title: String, _ hint: String, _ isOn: Binding<Bool>) -> some View {
        VStack(alignment: .leading, spacing: InlySpacing.xxs) {
            Toggle(title, isOn: isOn).tint(InlyColor.accent)
            InlyHintText(text: hint)
        }
    }

    /// Разрешение спрашиваем заранее: в беде системный вопрос помешает.
    private func setLive(_ enabled: Bool) {
        sos.setLive(enabled)
        if enabled { Task { access = await sos.source.request() } }
    }
}
