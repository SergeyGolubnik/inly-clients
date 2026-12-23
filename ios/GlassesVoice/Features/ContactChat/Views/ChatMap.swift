//
//  ChatMap.swift
//  Inly · Чат с контактом
//
//  Что делает: карта MapKit с точками людей и кругами точности (C-0118).
//  Зачем: одна карта для предпросмотра и просмотра; ключей и сторонних сервисов нет (ADR-106).
//  Связи: ChatLocationSheet, ChatLocationViewer.
//

import MapKit
import SwiftUI

/// Точка на карте.
struct ChatMapPoint: Identifiable, Equatable {
    /// Id сообщения.
    let id: String
    /// Широта.
    let latitude: Double
    /// Долгота.
    let longitude: Double
    /// Радиус точности, метры.
    var accuracy: Int?
    /// Чья точка.
    let name: String
    /// Давно не обновлялась.
    var dimmed = false

    /// Координата MapKit.
    var coordinate: CLLocationCoordinate2D { CLLocationCoordinate2D(latitude: latitude, longitude: longitude) }
}

/// Карта с точками.
struct ChatMap: View {
    /// Точки.
    let points: [ChatMapPoint]
    /// Держать точку в центре (предпросмотр).
    var follows = false
    /// Человек сам подвинул карту — показывать всех больше не навязываем.
    var moved: Binding<Bool> = .constant(false)
    /// Положение камеры.
    @State private var camera = MapCameraPosition.automatic

    /// Метки с именами и круги точности.
    var body: some View {
        Map(position: $camera) {
            ForEach(points) { point in
                if let accuracy = point.accuracy, accuracy > 0 {
                    MapCircle(center: point.coordinate, radius: CLLocationDistance(accuracy))
                        .foregroundStyle(InlyColor.accent.opacity(InlyOpacity.chipFill))
                }
                Marker(point.name, systemImage: InlySymbol.person, coordinate: point.coordinate)
                    .tint(point.dimmed ? InlyColor.swipeNeutral : InlyColor.accent)
            }
        }
        .onAppear { camera = .region(region) }
        .onChange(of: points) { _, _ in
            if follows || !moved.wrappedValue { camera = .region(region) }
        }
        .onChange(of: camera.positionedByUser) { _, byUser in if byUser { moved.wrappedValue = true } }
        .onChange(of: moved.wrappedValue) { _, value in if !value { withAnimation { camera = .region(region) } } }
    }

    /// Область, где видны все точки с кругами точности.
    private var region: MKCoordinateRegion {
        var rect = MKMapRect.null
        for point in points {
            let center = MKMapPoint(point.coordinate)
            let side = max(Self.minMeters, Double(point.accuracy ?? 0) * 3) * MKMapPointsPerMeterAtLatitude(point.latitude)
            rect = rect.union(MKMapRect(x: center.x - side / 2, y: center.y - side / 2, width: side, height: side))
        }
        guard !rect.isNull else { return MKCoordinateRegion(.world) }
        return MKCoordinateRegion(rect.insetBy(dx: -rect.width * 0.15, dy: -rect.height * 0.15))
    }

    /// Не приближать сильнее, м.
    private static let minMeters: Double = 600
}

#if DEBUG
#Preview("Карта") {
    ChatMap(points: [ChatMapPoint(id: "1", latitude: 52.51627, longitude: 13.3777, accuracy: 40, name: String("Anna"))])
}
#endif
