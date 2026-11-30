//
//  InlyAudioRouteButton.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: кнопка «Звук» панели звонка — круг 64 pt с символом текущего маршрута и подписью, по касанию — меню
//  «Звук через»: телефон у уха, динамик, гарнитуры (с отметкой выбранного). Одна гарнитура не нужна — меню всё равно,
//  как в мессенджерах; без гарнитур это переключатель «Телефон» ↔ «Динамик» тем же меню.
//  Зачем: план «Общение», фаза 5 (владелец 12.10, «как в WhatsApp»): выбор звука в звонке; кит не знает о сессии —
//  пункты даёт модель экрана.
//  Связи: InlyCallControlButton (тот же вид), InlyCallControlBar, CallActiveView, CallViewModel (пункты).
//

import SwiftUI

/// Кнопка «Звук» с меню маршрутов.
struct InlyAudioRouteButton: View {
    /// Пункт меню.
    struct Item: Identifiable, Equatable {
        /// Идентификатор пункта.
        let id: String
        /// Подпись (имя устройства или «Телефон» / «Динамик»).
        let title: String
        /// Символ устройства.
        let symbol: String
        /// Звук сейчас идёт сюда.
        let isSelected: Bool
    }

    /// Подпись под кнопкой («Звук»).
    let title: String
    /// Заголовок меню («Звук через»).
    let menuTitle: String
    /// Пункты меню.
    let items: [Item]
    /// Выбор пункта.
    let onSelect: (String) -> Void

    /// Выбранный пункт (символ кнопки).
    private var selected: Item? { items.first(where: \.isSelected) }

    /// Круг с символом текущего маршрута и меню по касанию.
    var body: some View {
        Menu {
            Section(menuTitle) {
                ForEach(items) { item in
                    Button { onSelect(item.id) } label: {
                        Label(item.title, sova: item.isSelected ? InlySymbol.checkmark : item.symbol)
                    }
                }
            }
        } label: {
            VStack(spacing: InlySpacing.xs) {
                Image(sova: selected?.symbol ?? InlySymbol.speaker)
                    .inlyFont(.screenTitle)
                    .foregroundStyle(isLoud ? InlyColor.screenBackground : InlyColor.textPrimary)
                    .frame(width: InlySize.callControl, height: InlySize.callControl)
                    .background(isLoud ? InlyColor.textPrimary : InlyColor.surfaceCardStroke, in: Circle())
                Text(title)
                    .inlyFont(.caption)
                    .foregroundStyle(InlyColor.textSecondary)
                    .lineLimit(1)
                    .minimumScaleFactor(InlyScale.compactLabel)
            }
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(title)
        .accessibilityValue(selected?.title ?? "")
        .accessibilityAddTraits(.isButton)
    }

    /// Звук не у уха (динамик или гарнитура) — кнопка залита, как «включённая».
    private var isLoud: Bool { selected.map { $0.symbol != InlySymbol.phone } ?? false }
}

#if DEBUG
#Preview("Кнопка «Звук»") {
    HStack(spacing: InlySpacing.xxl) {
        InlyAudioRouteButton(title: String("Audio"), menuTitle: String("Play audio through"), items: [
            .init(id: "receiver", title: String("Phone"), symbol: InlySymbol.phone, isSelected: true),
            .init(id: "speaker", title: String("Speaker"), symbol: InlySymbol.speaker, isSelected: false),
            .init(id: "glasses", title: String("RB Meta 00BH"), symbol: InlySymbol.glasses, isSelected: false),
        ]) { _ in }
        InlyAudioRouteButton(title: String("Audio"), menuTitle: String("Play audio through"), items: [
            .init(id: "receiver", title: String("Phone"), symbol: InlySymbol.phone, isSelected: false),
            .init(id: "airpods", title: String("AirPods3"), symbol: InlySymbol.airpods, isSelected: true),
        ]) { _ in }
    }
    .inlyPreviewCanvas()
}
#endif
