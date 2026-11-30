//
//  FakeAvatarBackend.swift
//  Inly · Тесты фото профиля
//
//  Что делает: сервер фото в памяти — версия своего фото, фото контактов по id, отказ по флагу, счётчик загрузок.
//  Зачем: AvatarStore и модели без сети (план 2026-10-15-user-avatar).
//  Связи: AvatarBackendProviding, AvatarStoreTests, ProfilePhotoViewModelTests.
//

import Foundation
import UIKit
@testable import GlassesVoice

/// Сервер фото для тестов.
@MainActor
final class FakeAvatarBackend: AvatarBackendProviding {
    /// Своя версия.
    var version: Int?
    /// Последнее отправленное фото.
    var uploaded: Data?
    /// Фото контактов (id → JPEG).
    var contactPhotos: [String: Data] = [:]
    /// Сколько раз скачивали фото контакта.
    var downloads = 0
    /// Отказ всех запросов (nil — успех).
    var failure: CallFailure?

    /// Своя версия.
    func myAvatarVersion() async throws -> Int? {
        if let failure { throw failure }
        return version
    }

    /// Своё фото — последнее отправленное.
    func myAvatar() async throws -> Data? {
        if let failure { throw failure }
        return version == nil ? nil : uploaded
    }
    /// Принять фото.
    func uploadAvatar(_ jpeg: Data) async throws -> Int {
        if let failure { throw failure }
        uploaded = jpeg
        version = (version ?? 0) + 1
        return version ?? 1
    }

    /// Удалить фото.
    func deleteAvatar() async throws {
        if let failure { throw failure }
        version = nil
    }

    /// Фото контакта.
    func contactAvatar(contactID: String) async throws -> Data? {
        if let failure { throw failure }
        downloads += 1
        return contactPhotos[contactID]
    }

    /// Квадратная картинка заданного цвета (для фото).
    static func image(width: CGFloat = 40, height: CGFloat = 40, color: UIColor = .red) -> UIImage {
        UIGraphicsImageRenderer(size: CGSize(width: width, height: height)).image { context in
            color.setFill()
            context.fill(CGRect(x: 0, y: 0, width: width, height: height))
        }
    }
}
