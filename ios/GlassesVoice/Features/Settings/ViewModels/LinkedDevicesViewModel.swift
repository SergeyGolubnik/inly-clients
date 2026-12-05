//
//  LinkedDevicesViewModel.swift
//  Inly · Настройки · Модель
//
//  Что делает: экран «Связанные устройства»: читает список устройств учётной записи при появлении и по «потянуть»,
//  показывает телефон этой учётной записи и привязанные устройства с датами привязки и активности, отвязывает после
//  вопроса, привязывает новое устройство по QR-коду компьютера (камера) и показывает отказ сервера текстом над списком.
//  Зачем: компьютер входит в Inly только с телефона (C-0040, ADR-055), поэтому список, привязка и отвязка живут рядом.
//  Связи: LinkedDevicesService (devices, link, unlink), QRScanner (камера), LinkedDevicesScreen, L10n.
//

import Foundation
import Observation
import UIKit

/// Модель экрана «Связанные устройства».
@MainActor
@Observable
final class LinkedDevicesViewModel {
    /// Строка списка устройств.
    struct Row: Identifiable, Equatable {
        /// Id устройства.
        let id: String
        /// Имя: «Этот телефон», имя от человека или название платформы.
        let title: String
        /// «Привязано <дата>»; nil — сервер дату не прислал.
        let linkedAtText: String?
        /// «Был в сети <дата>»; nil — устройство ещё не выходило в сеть.
        let lastSeenText: String?
        /// Символ строки: компьютер или телефон.
        let symbol: String
        /// Можно отвязать (у телефона учётной записи строки «Отвязать» нет).
        let canUnlink: Bool
    }

    /// Ошибка списка, привязки или отвязки.
    private(set) var errorText: String?
    /// Открыт лист со сканером QR.
    var isScanning = false
    /// Доступ к камере сканера.
    private(set) var cameraAccess: QRScanner.Access = .unknown
    /// Устройство, о котором спросили «Отвязать?».
    var unlinkTarget: Row?

    /// Сканер камеры (превью показывает его сессию).
    let scanner = QRScanner()
    /// Устройства учётной записи.
    private let service: LinkedDevicesService
    /// Идёт привязка: второй код из кадра не отправляется.
    private var isLinking = false

    /// Модель над сервисом устройств; список — `refresh`.
    init(service: LinkedDevicesService) {
        self.service = service
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer) {
        self.init(service: container.linkedDevices)
    }

    /// Строки списка: телефон учётной записи первым, дальше привязанные.
    var rows: [Row] {
        service.devices.map { device in
            Row(id: device.id,
                title: title(for: device),
                linkedAtText: device.linkedAt.map { L10n.LinkedDevices.linkedAt(dateText($0)) },
                lastSeenText: device.lastSeenAt.map { L10n.LinkedDevices.lastSeen(dateText($0)) },
                symbol: device.platform == Self.platformDesktop ? InlySymbol.link : InlySymbol.phone,
                canUnlink: !device.primary)
        }
    }

    /// Привязать ещё одно устройство можно (меньше четырёх).
    var canLink: Bool { service.linked.count < LinkedDevicesService.maxLinked }

    /// Прочитать список с сервера (появление экрана, «потянуть», «Повторить» после отказа).
    func refresh() async {
        // `refresh()` сервиса отдаёт только «получилось»: общий отказ сервера, точные причины — у привязки и отвязки.
        let loaded = await service.refresh()
        errorText = loaded ? nil : L10n.Backend.errorHttp
    }

    // MARK: - Привязка

    /// «Привязать устройство»: лист со сканером.
    func startScan() {
        guard canLink else { return }
        errorText = nil
        isScanning = true
    }

    /// Лист со сканером закрыт.
    func stopScan() {
        scanner.stop()
        isScanning = false
        cameraAccess = .unknown
    }

    /// Лист со сканером открылся: разрешение камеры и запуск.
    func startScanner() async {
        scanner.onCode = { [weak self] text in Task { await self?.scanned(text) } }
        #if DEBUG
        // Пульт: QR десктопа из аргумента запуска — у симулятора нет камеры.
        if let code = LaunchArgument.linkCode.value {
            await scanned(code)
            return
        }
        #endif
        cameraAccess = await scanner.prepare()
        if cameraAccess == .granted { scanner.start() }
    }

    /// В кадре прочитан текст [text]: подходит только QR привязки (`inly-link:`), чужие коды — молча мимо.
    func scanned(_ text: String) async {
        guard !isLinking, text.hasPrefix(LinkedDevicesService.qrPrefix) else { return }
        isLinking = true
        defer { isLinking = false }
        scanner.stop()
        cameraAccess = .unknown
        isScanning = false
        do {
            try await service.link(scanned: text)
            errorText = nil
        } catch {
            errorText = failureText(error)
        }
    }

    /// «Открыть настройки» при отказе камеры: страница Inly в Настройках iPhone.
    func openSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }

    // MARK: - Отвязка

    /// «Отвязать» у устройства: сначала вопрос.
    func askUnlink(_ row: Row) {
        unlinkTarget = row
    }

    /// Вопрос закрыт без отвязки.
    func cancelUnlink() {
        unlinkTarget = nil
    }

    /// «Отвязать» подтверждено: устройство уходит с сервера, список — без него.
    func unlinkConfirmed(_ row: Row) async {
        unlinkTarget = nil
        do {
            try await service.unlink(id: row.id)
            errorText = nil
        } catch {
            errorText = failureText(error)
        }
    }

    // MARK: - Подписи

    /// Имя устройства: «Этот телефон», имя от человека или название платформы.
    private func title(for device: LinkedDevice) -> String {
        // Имя, которое дал человек или сервер.
        let name = device.name?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if device.current { return L10n.LinkedDevices.thisPhone }
        if !name.isEmpty { return name }
        if device.platform == Self.platformDesktop { return L10n.LinkedDevices.computer }
        if device.platform == Self.platformIos { return L10n.LinkedDevices.platformIos }
        return L10n.LinkedDevices.platformAndroid
    }

    /// Дата на языке телефона.
    private func dateText(_ date: Date) -> String {
        date.formatted(date: .abbreviated, time: .omitted)
    }

    /// Причина отказа словами: устаревший код, предел устройств, нет сети, прочее.
    private func failureText(_ error: Error) -> String {
        switch error as? LinkedDevicesFailure {
        case .some(.codeInvalid): return L10n.LinkedDevices.errorCodeExpired
        case .some(.tooMany): return L10n.LinkedDevices.errorTooMany
        case .some(.network): return L10n.Common.errorNoInternet
        case .some(.server), .none: return L10n.Backend.errorHttp
        }
    }

    /// Платформа привязанного компьютера в ответе сервера.
    private static let platformDesktop = "desktop"
    /// Платформа привязанного iPhone в ответе сервера.
    private static let platformIos = "ios"
}
