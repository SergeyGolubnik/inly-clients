//
//  ChatLocationViewer.swift
//  Inly · Чат с контактом
//
//  Что делает: карта участников на весь экран (C-0118): разовая точка или все идущие трансляции чата, свежесть, открытие в Картах.
//  Зачем: родные видят на одной карте, кто где; чужое приложение карт открывается только по кнопке.
//  Связи: ContactChatScreen, ChatGeo, ChatMap, ChatLocationUi.
//

import MapKit
import SwiftUI

/// Просмотр геопозиции.
struct ChatLocationViewer: View {
    /// Строки с точками.
    let rows: [ChatMessageRow]
    /// Имя собеседника личного чата.
    let peer: String
    /// Закрыть карту.
    let onClose: () -> Void
    /// Карту двигали руками.
    @State private var moved = false

    /// Карта и люди под ней.
    var body: some View {
        NavigationStack {
            // Свежесть точки меняется и без новых данных.
            TimelineView(.periodic(from: .now, by: 30)) { context in
                VStack(spacing: 0) {
                    ChatMap(points: points(context.date), moved: $moved)
                    ScrollView { people.padding(InlySpacing.l) }
                        .frame(maxHeight: InlySize.illustrationCanvas)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .background(InlyColor.screenBackground)
            .navigationTitle(L10n.Chat.locationTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button(L10n.Common.actionClose, action: onClose) }
            }
        }
    }

    /// Имя у точки.
    private func name(_ row: ChatMessageRow) -> String { row.isMine ? L10n.Chat.locationMe : row.authorName ?? peer }

    /// Точки карты; давние — приглушены.
    private func points(_ now: Date) -> [ChatMapPoint] {
        rows.compactMap { row in
            guard let place = row.location, let latitude = place.latitude, let longitude = place.longitude else { return nil }
            return ChatMapPoint(id: row.id, latitude: latitude, longitude: longitude, accuracy: place.accuracy, name: name(row),
                                dimmed: place.isStale(now))
        }
    }

    /// Участники: имя, свежесть и переход в Карты.
    private var people: some View {
        VStack(alignment: .leading, spacing: InlySpacing.m) {
            if moved, rows.count > 1 { ChatLargeButton(title: L10n.Chat.locationShowAll) { moved = false } }
            ForEach(rows) { row in
                if let place = row.location {
                    VStack(alignment: .leading, spacing: InlySpacing.xxs) {
                        Text(name(row)).inlyFont(.headline).foregroundStyle(InlyColor.textPrimary)
                        ForEach(place.details, id: \.self) { line in
                            Text(line).inlyFont(.callout).foregroundStyle(InlyColor.textSecondary)
                        }
                        ChatLargeButton(title: L10n.Chat.locationOpenMaps, symbol: InlySymbol.directions) { open(place, name(row)) }
                            .padding(.top, InlySpacing.xxs)
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    /// Открывает точку в «Картах» по нажатию человека.
    private func open(_ place: ChatLocationUi, _ name: String) {
        guard let latitude = place.latitude, let longitude = place.longitude else { return }
        let item: MKMapItem
        if #available(iOS 26.0, *) {
            item = MKMapItem(location: CLLocation(latitude: latitude, longitude: longitude), address: nil)
        } else {
            item = MKMapItem(placemark: MKPlacemark(coordinate: CLLocationCoordinate2D(latitude: latitude, longitude: longitude)))
        }
        item.name = name
        item.openInMaps()
    }

    /// Что показать: разовую точку — одну, трансляцию — вместе с остальными идущими.
    static func shown(_ opened: String, in entries: [ChatTimelineEntry]) -> [ChatMessageRow] {
        let rows = entries.compactMap { entry -> ChatMessageRow? in
            guard case .message(let row) = entry, row.location?.hasPoint == true else { return nil }
            return row
        }
        guard let row = rows.first(where: { $0.id == opened }) else { return [] }
        return row.location?.isLive == true ? rows.filter { $0.location?.isLive == true } : [row]
    }
}
