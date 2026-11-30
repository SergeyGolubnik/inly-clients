//
//  ProfilePhotoViewModel.swift
//  Inly · Настройки · Модель «Фото профиля»
//
//  Что делает: своё фото профиля — выбор из галереи (`PhotosPicker`, разрешение на фото не нужно), отправка на сервер
//  через AvatarStore, удаление; ошибка — текст под строкой.
//  Зачем: план 2026-10-15-user-avatar (владелец 15.10: своё фото и его передача контактам).
//  Связи: AvatarStore, ContactsStore (имя — инициалы без фото), SettingsProfilePhotoRow; ProfilePhotoViewModelTests.
//

import Foundation
import Observation
import PhotosUI
import SwiftUI
import UIKit

/// Модель строки «Фото профиля».
@MainActor
@Observable
final class ProfilePhotoViewModel {
    /// Выбранное в галерее (сбрасывается после загрузки).
    var pickerItem: PhotosPickerItem? {
        didSet { if pickerItem != nil { Task { await takePicked() } } }
    }
    /// Ошибка последнего действия; nil — нет.
    private(set) var errorText: String?

    /// Фото профиля.
    @ObservationIgnored private let avatars: AvatarStore
    /// Имя для инициалов, пока фото нет.
    @ObservationIgnored private let displayName: () -> String

    /// Модель над хранилищем фото и именем.
    init(avatars: AvatarStore, displayName: @escaping () -> String) {
        self.avatars = avatars
        self.displayName = displayName
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer) {
        self.init(avatars: container.avatars, displayName: { [store = container.communication.store] in store.displayName })
    }

    /// Своё фото; nil — инициалы.
    var image: UIImage? { avatars.myImage }

    /// Инициалы из «Как вас называть?» (пусто — сова).
    var initials: String { InlyAvatar.initials(of: displayName()) }

    /// Идёт отправка или удаление.
    var isBusy: Bool { avatars.isBusy }

    /// Можно удалить (фото есть).
    var canRemove: Bool { avatars.myImage != nil }

    /// Выбранное фото → сервер.
    func takePicked() async {
        guard let item = pickerItem else { return }
        pickerItem = nil
        guard let data = try? await item.loadTransferable(type: Data.self), let image = UIImage(data: data) else {
            errorText = L10n.Communication.settingsPhotoFailed
            return
        }
        await set(image)
    }

    /// Поставить фото (из галереи или теста).
    func set(_ image: UIImage) async {
        errorText = await avatars.setMyPhoto(image) ? nil : L10n.Communication.settingsPhotoFailed
    }

    /// Удалить фото.
    func remove() async {
        errorText = await avatars.removeMyPhoto() ? nil : L10n.Communication.settingsPhotoFailed
    }
}
