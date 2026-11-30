//
//  ProfilePhotoViewModelTests.swift
//  Inly · Тесты Настроек
//
//  Что делает: строка «Фото профиля» — инициалы из имени, поставить фото, удалить, ошибка сервера — текст.
//  Зачем: план 2026-10-15-user-avatar.
//  Связи: ProfilePhotoViewModel, AvatarStore, FakeAvatarBackend.
//

import XCTest
@testable import GlassesVoice

/// Тесты модели «Фото профиля».
@MainActor
final class ProfilePhotoViewModelTests: XCTestCase {
    /// Инициалы, поставить, удалить; отказ — текст ошибки.
    func testSetRemoveAndFailure() async {
        let backend = FakeAvatarBackend()
        let model = ProfilePhotoViewModel(avatars: AvatarStore(backend: backend, cacheDirectory: nil, myFileURL: nil),
                                          displayName: { "Анна Петрова" })
        XCTAssertEqual(model.initials, "АП")
        XCTAssertFalse(model.canRemove)
        await model.set(FakeAvatarBackend.image())
        XCTAssertTrue(model.canRemove)
        XCTAssertNil(model.errorText)
        backend.failure = .network("offline")
        await model.remove()
        XCTAssertEqual(model.errorText, L10n.Communication.settingsPhotoFailed)
        backend.failure = nil
        await model.remove()
        XCTAssertFalse(model.canRemove)
        XCTAssertNil(model.errorText)
    }
}
