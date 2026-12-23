//
//  LocationSource.swift
//  Inly · Геопозиция
//
//  Что делает: точки телефона через CoreLocation (C-0118): разрешение «При использовании», поток точек, фон по просьбе.
//  Зачем: точка берётся только пока открыт лист отправки или идёт трансляция; в фоне iOS показывает свой индикатор.
//  Связи: LiveLocationController, ChatGeo, ADR-105.
//

import CoreLocation

/// Что разрешил человек.
enum LocationAccess: Equatable {
    /// Ещё не спрашивали.
    case unknown
    /// Запрещено.
    case none
    /// Приблизительная геопозиция.
    case approximate
    /// Точная геопозиция.
    case precise

    /// Точки можно брать.
    var isAllowed: Bool { self == .approximate || self == .precise }
}

/// Точка телефона.
struct LocationFix: Equatable {
    /// Широта.
    let latitude: Double
    /// Долгота.
    let longitude: Double
    /// Радиус точности, метры; nil — неизвестен.
    let accuracy: Int?
    /// Когда получена.
    let at: Date
}

/// Источник точек.
@MainActor
protocol LocationSource: AnyObject {
    /// Разрешение сейчас.
    func access() -> LocationAccess
    /// Геопозиция включена в системе.
    func isEnabled() async -> Bool
    /// Спрашивает разрешение «При использовании», если ещё не спрашивали; ответ человека.
    func request() async -> LocationAccess
    /// Точки телефона, пока поток слушают; `background` — продолжать со скрытым приложением. Без разрешения — пусто.
    func fixes(background: Bool) -> AsyncStream<LocationFix>
}

/// Точки CoreLocation.
@MainActor
final class SystemLocationSource: LocationSource {
    /// Диспетчер для разрешения: живёт, пока жив источник.
    private lazy var asking = LocationFeed()

    func access() -> LocationAccess { asking.access }

    func isEnabled() async -> Bool {
        // Системный запрос может ждать: не на главном потоке.
        await Task.detached { CLLocationManager.locationServicesEnabled() }.value
    }

    func request() async -> LocationAccess {
        guard asking.access == .unknown else { return asking.access }
        return await asking.ask()
    }

    func fixes(background: Bool) -> AsyncStream<LocationFix> {
        AsyncStream(bufferingPolicy: .bufferingNewest(1)) { continuation in
            let feed = LocationFeed()
            guard feed.access.isAllowed else {
                continuation.finish()
                return
            }
            feed.onFix = { continuation.yield($0) }
            feed.start(background: background)
            continuation.onTermination = { _ in Task { @MainActor in feed.stop() } }
        }
    }
}

/// Один диспетчер CoreLocation с делегатом.
@MainActor
private final class LocationFeed: NSObject, CLLocationManagerDelegate {
    /// Новая точка.
    var onFix: ((LocationFix) -> Void)?
    /// Диспетчер системы.
    private let manager = CLLocationManager()
    /// Ждут ответа на запрос разрешения.
    private var waiting: [CheckedContinuation<LocationAccess, Never>] = []

    /// Делегат ставится сразу: ответы приходят на главном потоке, где создан диспетчер.
    override init() {
        super.init()
        manager.delegate = self
    }

    /// Разрешение сейчас.
    var access: LocationAccess {
        switch manager.authorizationStatus {
        case .notDetermined: return .unknown
        case .authorizedWhenInUse, .authorizedAlways:
            return manager.accuracyAuthorization == .fullAccuracy ? .precise : .approximate
        default: return .none
        }
    }

    /// Спрашивает человека и ждёт ответа.
    func ask() async -> LocationAccess {
        await withCheckedContinuation { continuation in
            waiting.append(continuation)
            manager.requestWhenInUseAuthorization()
        }
    }

    /// Начинает поток точек.
    func start(background: Bool) {
        manager.desiredAccuracy = kCLLocationAccuracyNearestTenMeters
        manager.activityType = .other
        // Пауза системы с разрешением «При использовании» сама не кончается — трансляция молча оборвалась бы.
        manager.pausesLocationUpdatesAutomatically = false
        if background {
            manager.allowsBackgroundLocationUpdates = true
            manager.showsBackgroundLocationIndicator = true
        }
        manager.startUpdatingLocation()
    }

    /// Точки больше не нужны.
    func stop() {
        onFix = nil
        manager.stopUpdatingLocation()
        manager.delegate = nil
    }

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        MainActor.assumeIsolated {
            guard access != .unknown else { return }
            let ready = waiting
            waiting = []
            for continuation in ready { continuation.resume(returning: access) }
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let last = locations.last, CLLocationCoordinate2DIsValid(last.coordinate), last.horizontalAccuracy >= 0 else { return }
        let fix = LocationFix(latitude: last.coordinate.latitude, longitude: last.coordinate.longitude,
                              accuracy: Int(last.horizontalAccuracy.rounded(.up)), at: last.timestamp)
        MainActor.assumeIsolated { onFix?(fix) }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        // Точки пока нет: система попробует ещё, отзыв разрешения замечает LiveLocationController.
        let code = (error as NSError).code
        MainActor.assumeIsolated { AppLog.shared.note(.talk, "геопозиция: точка не получена (\(code))") }
    }
}
