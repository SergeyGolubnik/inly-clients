//
//  DeviceDataErasing.swift
//  Inly · Сервер: удаление данных устройства
//
//  Что делает: протокол «попросить сервер забыть устройство» и живая реализация поверх `BackendSessionClient`.
//  Зачем: сеть не живёт во вью (ADR-0009): «Настройки» зовут удаление через SettingsViewModel, а тесты подменяют
//  сервер фейком без сети. Удаление — только для обычного пользователя: клиент входит по токену устройства.
//  Связи: BackendSessionClient (deleteMyData), SettingsViewModel, SettingsViewModelTests (фейк).
//

import Foundation

/// Удаляет аккаунт с основного устройства.
protocol DeviceDataErasing {
    /// Удаление подтверждено и сохранено в этой установке.
    var accountDeleted: Bool { get }
    /// Просит сервер по адресу `baseURL` забыть устройство; ошибка сети или сервера — исключение.
    func eraseDeviceData(at baseURL: URL) async throws
}

/// Удаление данных устройства на сервере Inly.
struct BackendDeviceDataEraser: DeviceDataErasing {
    /// Удаление запоминается и после перезапуска приложения.
    var accountDeleted: Bool { DeviceIdentity.shared.accountDeleted }

    /// Клиент по токену устройства (пустой токен владельца) просит сервер забыть устройство.
    func eraseDeviceData(at baseURL: URL) async throws {
        // Клиент без токена владельца: удаляется запись именно этого устройства.
        let client = BackendSessionClient(baseURL: baseURL, appToken: "")
        try await client.deleteMyData()
    }
}
