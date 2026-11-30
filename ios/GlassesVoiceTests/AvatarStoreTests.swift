//
//  AvatarStoreTests.swift
//  Inly · Тесты фото профиля
//
//  Что делает: JPEG фото — квадрат 512 и не больше предела; фото контакта грузится по версии один раз, новая версия —
//  заново, без версии — нет фото; своё фото ставится и удаляется, отказ сервера оставляет прежнее; кадр канала
//  `profile` и поле `avatar_version` контакта разбираются.
//  Зачем: план 2026-10-15-user-avatar.
//  Связи: AvatarImage, AvatarStore, FakeAvatarBackend, DeviceChannelEvent, ContactRecord.
//

import XCTest
@testable import GlassesVoice

/// Тесты фото профиля.
@MainActor
final class AvatarStoreTests: XCTestCase {
    /// Широкое фото → квадрат 512 × 512, JPEG не больше предела.
    func testJPEGIsSquareAndSmall() throws {
        let data = try XCTUnwrap(AvatarImage.jpeg(from: FakeAvatarBackend.image(width: 1600, height: 900)))
        XCTAssertLessThanOrEqual(data.count, AvatarImage.maxBytes)
        let image = try XCTUnwrap(UIImage(data: data))
        XCTAssertEqual(image.size.width * image.scale, AvatarImage.side)
        XCTAssertEqual(image.size.height * image.scale, AvatarImage.side)
        XCTAssertNil(AvatarImage.jpeg(from: UIImage()), "an empty image gives nothing")
    }

    /// Фото контакта: без версии — нет; версия грузится один раз; новая версия — заново.
    func testContactPhotoByVersion() async throws {
        let backend = FakeAvatarBackend()
        backend.contactPhotos["c1"] = try XCTUnwrap(AvatarImage.jpeg(from: FakeAvatarBackend.image()))
        let store = AvatarStore(backend: backend, cacheDirectory: nil, myFileURL: nil)
        XCTAssertNil(store.image(for: "c1", version: nil))
        XCTAssertNil(store.image(for: "c1", version: 1), "loading in the background")
        try await waitUntil { store.images["c1"] != nil }
        XCTAssertNotNil(store.image(for: "c1", version: 1))
        XCTAssertEqual(backend.downloads, 1)
        XCTAssertNotNil(store.image(for: "c1", version: 2), "the old photo stays while the new one loads")
        try await waitUntil { backend.downloads == 2 }
    }

    /// Своё фото: ставится (сервер получил JPEG), удаляется; отказ — false и прежнее фото.
    func testMyPhoto() async throws {
        let backend = FakeAvatarBackend()
        let store = AvatarStore(backend: backend, cacheDirectory: nil, myFileURL: nil)
        let ok = await store.setMyPhoto(FakeAvatarBackend.image(width: 800, height: 800))
        XCTAssertTrue(ok)
        XCTAssertNotNil(store.myImage)
        XCTAssertEqual(backend.version, 1)
        XCTAssertNotNil(backend.uploaded)
        backend.failure = .network("offline")
        let removed = await store.removeMyPhoto()
        XCTAssertFalse(removed)
        XCTAssertNotNil(store.myImage, "a failed delete keeps the photo")
        backend.failure = nil
        let removedNow = await store.removeMyPhoto()
        XCTAssertTrue(removedNow)
        XCTAssertNil(store.myImage)
    }

    /// После переустановки своё фото берётся с сервера; фото нет — второй раз не спрашивает (Ф9c часть 2).
    func testRestoreMyPhoto() async throws {
        let backend = FakeAvatarBackend()
        backend.uploaded = AvatarImage.jpeg(from: FakeAvatarBackend.image(width: 600, height: 600))
        backend.version = 3
        let store = AvatarStore(backend: backend, cacheDirectory: nil, myFileURL: nil)
        XCTAssertNil(store.myImage, "a fresh install has no file")
        await store.restoreMyPhoto()
        XCTAssertNotNil(store.myImage)
        let empty = AvatarStore(backend: FakeAvatarBackend(), cacheDirectory: nil, myFileURL: nil)
        await empty.restoreMyPhoto()
        XCTAssertNil(empty.myImage, "no photo on the server")
    }

    /// Кадр канала `profile` и поле `avatar_version` контакта.
    func testParsing() {
        XCTAssertEqual(DeviceChannelEvent.parse(["type": "profile", "contact_id": "C1", "avatar_version": 3]),
                       .profile(contactID: "c1", avatarVersion: 3))
        XCTAssertEqual(DeviceChannelEvent.parse(["type": "profile", "contact_id": "c1", "avatar_version": NSNull()]),
                       .profile(contactID: "c1", avatarVersion: nil))
        XCTAssertEqual(ContactRecord(json: ["id": "c1", "avatar_version": 2])?.avatarVersion, 2)
        XCTAssertNil(ContactRecord(json: ["id": "c1"])?.avatarVersion)
    }

    /// Ждёт условия до 2 с.
    private func waitUntil(_ condition: () -> Bool) async throws {
        for _ in 0..<100 where !condition() { try await Task.sleep(for: .milliseconds(20)) }
        XCTAssertTrue(condition())
    }
}
