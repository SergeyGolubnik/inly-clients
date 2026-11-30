//
//  CallKitPolicy.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: решает, идут ли звонки через CallKit: сборка с флагом `CALLKIT_ENABLED` (Features.xcconfig → условие
//  `CALLKIT`), сервер не выключил (`features.callkit` каталога, запомненный на устройстве) и магазин не китайский
//  (CallKit в Китае запрещён). Иначе — как в TF-1: входящий обычным пушем, звонок на переднем плане.
//  Зачем: план «Общение», фаза 5 и вопрос 16 — линия отсечения: CallKit выключается флагом сборки или сервера без
//  правки кода.
//  Связи: AppContainer (каталог, магазин), CallEngine (исходящий через систему или нет), VoIPPushService (регистрация).
//

import Foundation

/// Правило включения CallKit.
@MainActor
final class CallKitPolicy {
    /// Сборка с CallKit (`CALLKIT_ENABLED = YES` в Features.xcconfig).
    static var isBuilt: Bool {
        #if CALLKIT
        return true
        #else
        return false
        #endif
    }

    /// Хранилище запомненных значений.
    private let defaults: UserDefaults

    /// Правило над `defaults` (тесты передают свой набор).
    init(defaults: UserDefaults) {
        self.defaults = defaults
    }

    /// Сервер разрешил CallKit (последний ответ каталога; до первого ответа — нет).
    var serverAllows: Bool { defaults.bool(forKey: StorageKeys.Defaults.callKitServer) }

    /// Страна магазина App Store (ISO 3166-1 alpha-3, как у StoreKit), запомненная при прошлом запуске.
    var storefront: String? { defaults.string(forKey: StorageKeys.Defaults.callStorefront) }

    /// Магазин китайский — CallKit нельзя.
    var isChina: Bool { storefront?.uppercased() == "CHN" }

    /// Звонки идут через CallKit.
    var isEnabled: Bool { Self.isBuilt && serverAllows && !isChina }

    /// VoIP-пуши можно принимать (сборка с CallKit и магазин не китайский; сервер решает, слать ли их).
    var acceptsVoIP: Bool { Self.isBuilt && !isChina }

    /// Запоминает ответ каталога (`features.callkit`).
    func remember(serverAllows: Bool) {
        defaults.set(serverAllows, forKey: StorageKeys.Defaults.callKitServer)
    }

    /// Запоминает страну магазина.
    func remember(storefront: String?) {
        defaults.set(storefront, forKey: StorageKeys.Defaults.callStorefront)
    }
}
