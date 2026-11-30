//
// PhonePhotosPublisher.swift
// Inly iOS · Services · Устройства
//
// Что делает: шлёт привязанным устройствам снимок фото из телефонной книги (C-0043, ADR-057): всем — когда снимок изменился
// с последней удачной рассылки (отпечаток в UserDefaults), одному — по его `photos_request` (всегда).
// Зачем: на десктопе у контакта без своего фото в Inly — то же фото из книги, что на iPhone.
// Связи: AppContainer.refreshPhoneBook (новый снимок), onAccount `.photosRequest`; PhotosPackage, HistoryUploader.sendPhotos;
// пара на Kotlin — ServicesGraph.publishPhonePhotos.
//

import Foundation

/// Рассылка снимка фото из книги.
@MainActor
final class PhonePhotosPublisher {
    /// Ключ отпечатка последнего разосланного снимка.
    static let sentKey = "inly.photos_sent"

    /// Последний снимок книги: id контакта → миниатюра; nil — книга ещё не читалась.
    private(set) var photos: [String: Data]?
    /// Ждут снимок (просили до чтения книги).
    private var waiting: Set<String> = []
    /// Идёт рассылка.
    private var busy = false
    private let devices: LinkedDevicesService
    private let client: () -> BackendSessionClient?
    private let defaults: UserDefaults

    init(devices: LinkedDevicesService, client: @escaping () -> BackendSessionClient?, defaults: UserDefaults) {
        self.devices = devices
        self.client = client
        self.defaults = defaults
    }

    /// Новый снимок книги: разослать, если изменился (и тем, кто ждал).
    func update(_ photos: [String: Data]) {
        self.photos = photos
        let asked = waiting
        waiting = []
        Task {
            for id in asked { await publish(to: id) }
            await publish(to: nil)
        }
    }

    /// Устройство `deviceID` просит снимок.
    func request(from deviceID: String) {
        guard photos != nil else { waiting.insert(deviceID); return }
        Task { await publish(to: deviceID) }
    }

    /// `to` — одному (всегда), nil — всем, если снимок изменился.
    private func publish(to: String?) async {
        guard let photos, !busy else { return }
        let digest = PhotosPackage.digest(photos)
        if to == nil, defaults.string(forKey: Self.sentKey) == digest { return }
        busy = true
        defer { busy = false }
        guard await devices.refresh(), devices.devices.first(where: \.current)?.primary == true, let client = client() else { return }
        var ok = true
        for device in devices.linked where to == nil || device.id == to {
            guard let key = device.publicKey else { continue }
            let sent = await HistoryUploader.sendPhotos(photos, deviceID: device.id, publicKey: key, client: client)
            AppLog.shared.note(.talk, "фото книги: снимок \(photos.count) шт. \(sent ? "загружен" : "не загрузился")")
            ok = ok && sent
        }
        if to == nil, ok { defaults.set(digest, forKey: Self.sentKey) }
    }
}
