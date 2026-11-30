//
//  AvatarStore.swift
//  Inly · Сервисы / Общение
//
//  Что делает: фото профиля — своё (поставить, удалить; копия в Application Support для Настроек) и контактов (по
//  версии из `/v1/contacts` или кадра канала `profile`: память → кэш на диске → сервер; пока грузится новое — старое).
//  Зачем: план 2026-10-15-user-avatar (владелец 15.10: фото на сервере, видят контакты и гость по ссылке); строка
//  «Чаты», шапка чата, «Инфо» и звонок показывают фото вместо инициалов.
//  Связи: AvatarBackendProviding, AvatarImage, CommunicationViewModel, ContactChatViewModel, ContactDetailViewModel,
//  CallViewModel, ProfilePhotoViewModel; AvatarStoreTests.
//

import Foundation
import Observation
import UIKit

/// Фото профиля: своё и контактов.
@MainActor
@Observable
final class AvatarStore {
    /// Своё фото (nil — нет).
    private(set) var myImage: UIImage?
    /// Идёт загрузка или удаление своего фото.
    private(set) var isBusy = false
    /// Фото контактов по id контакта (последняя загруженная версия).
    private(set) var images: [String: UIImage] = [:]
    /// Фото связанных карточек телефонной книги: id контакта → фото.
    private(set) var phoneImages: [String: UIImage] = [:]

    /// Загруженная версия фото по id контакта.
    @ObservationIgnored private var versions: [String: Int] = [:]
    /// Проверка «своё фото на сервере» уже закончилась (восстановлено или его нет).
    @ObservationIgnored private var restoreChecked = false
    /// Загрузки в пути («id-vN»).
    @ObservationIgnored private var inFlight: Set<String> = []
    /// Сервер фото.
    @ObservationIgnored private let backend: any AvatarBackendProviding
    /// Папка кэша фото контактов; nil — только память (тесты, превью).
    @ObservationIgnored private let cacheDirectory: URL?
    /// Файл своего фото; nil — только память.
    @ObservationIgnored private let myFileURL: URL?
    /// Журнал.
    @ObservationIgnored private let log = AppLog.shared

    /// Хранилище над сервером и папками (своё фото читается сразу).
    init(backend: any AvatarBackendProviding, cacheDirectory: URL?, myFileURL: URL?) {
        self.backend = backend
        self.cacheDirectory = cacheDirectory
        self.myFileURL = myFileURL
        if let myFileURL, let data = try? Data(contentsOf: myFileURL) { myImage = UIImage(data: data) }
    }

    /// Кэш фото контактов по умолчанию: Caches/Avatars.
    static func defaultCacheDirectory() -> URL? {
        FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first?.appendingPathComponent("Avatars", isDirectory: true)
    }

    /// Своё фото по умолчанию: Application Support/Avatars/me.jpg.
    static func defaultMyFileURL() -> URL? {
        FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first?
            .appendingPathComponent("Avatars", isDirectory: true).appendingPathComponent("me.jpg")
    }

    // MARK: - Фото контактов

    /// Фото контакта версии `version`: из памяти; другой версии ещё нет — загрузка в фоне, а пока прежнее фото (или nil).
    /// Своего фото в Inly нет — фото из связанного контакта телефонной книги (C-0018, ADR-043).
    func image(for contactID: String, version: Int?) -> UIImage? {
        guard let version else { return phoneImages[contactID] }
        if versions[contactID] != version { request(contactID, version: version) }
        return images[contactID] ?? phoneImages[contactID]
    }

    /// Фото из телефонной книги: только в памяти.
    func setPhoneImages(_ photos: [String: UIImage]) {
        phoneImages = photos
    }

    /// Загрузка версии в фоне (одна на версию).
    private func request(_ contactID: String, version: Int) {
        // Ключ загрузки.
        let key = "\(contactID)-v\(version)"
        guard !inFlight.contains(key) else { return }
        inFlight.insert(key)
        Task { await load(contactID, version: version, key: key) }
    }

    /// Диск, иначе сервер (и запись на диск); готово — в память.
    private func load(_ contactID: String, version: Int, key: String) async {
        defer { inFlight.remove(key) }
        // Файл этой версии.
        let file = cacheDirectory?.appendingPathComponent("\(key).jpg")
        var data = file.flatMap { try? Data(contentsOf: $0) }
        if data == nil {
            data = try? await backend.contactAvatar(contactID: contactID)
            if let data, let file { store(data, at: file, replacingOlderOf: contactID) }
        }
        guard let data, let image = UIImage(data: data) else { return }
        versions[contactID] = version
        images[contactID] = image
    }

    /// Записывает файл версии и удаляет прежние версии этого контакта.
    private func store(_ data: Data, at file: URL, replacingOlderOf contactID: String) {
        guard let directory = cacheDirectory else { return }
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        // Прежние версии контакта.
        let old = (try? FileManager.default.contentsOfDirectory(atPath: directory.path))?.filter { $0.hasPrefix("\(contactID)-v") } ?? []
        for name in old { try? FileManager.default.removeItem(at: directory.appendingPathComponent(name)) }
        try? data.write(to: file, options: .atomic)
    }

    // MARK: - Своё фото

    /// Поставить своё фото: квадрат 512 JPEG → сервер → копия на диске; false — не удалось (фото прежнее).
    func setMyPhoto(_ image: UIImage) async -> Bool {
        guard let jpeg = AvatarImage.jpeg(from: image) else { return false }
        isBusy = true
        defer { isBusy = false }
        do {
            let version = try await backend.uploadAvatar(jpeg)
            if let myFileURL {
                try? FileManager.default.createDirectory(at: myFileURL.deletingLastPathComponent(), withIntermediateDirectories: true)
                try? jpeg.write(to: myFileURL, options: .atomic)
            }
            myImage = UIImage(data: jpeg)
            log.note(.talk, "фото профиля: поставлено (v\(version), \(jpeg.count / 1024) КБ)")
            return true
        } catch {
            log.note(.talk, "фото профиля: не поставлено — \(error.localizedDescription)")
            return false
        }
    }

    /// После переустановки своего фото на диске нет, а на сервере оно есть: забрать (Ф9c часть 2). Раз за запуск, пока не
    /// удастся или сервер не скажет «фото нет».
    func restoreMyPhoto() async {
        guard myImage == nil, !isBusy, !restoreChecked else { return }
        do {
            guard try await backend.myAvatarVersion() != nil, let data = try await backend.myAvatar(), let image = UIImage(data: data) else {
                restoreChecked = true
                return
            }
            if let myFileURL {
                try? FileManager.default.createDirectory(at: myFileURL.deletingLastPathComponent(), withIntermediateDirectories: true)
                try? data.write(to: myFileURL, options: .atomic)
            }
            myImage = image
            restoreChecked = true
            log.note(.talk, "фото профиля: восстановлено с сервера")
        } catch {
            log.note(.talk, "фото профиля: не восстановлено — \(error.localizedDescription)")
        }
    }

    /// Удалить своё фото на сервере и здесь; false — не удалось.
    func removeMyPhoto() async -> Bool {
        isBusy = true
        defer { isBusy = false }
        do {
            try await backend.deleteAvatar()
            if let myFileURL { try? FileManager.default.removeItem(at: myFileURL) }
            myImage = nil
            log.note(.talk, "фото профиля: удалено")
            return true
        } catch {
            log.note(.talk, "фото профиля: не удалено — \(error.localizedDescription)")
            return false
        }
    }
}
