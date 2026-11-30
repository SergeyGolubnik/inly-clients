//
//  SettingsStorageViewModel.swift
//  Inly · Настройки · Модель
//
//  Что делает: «Данные и хранилище»: правила автозагрузки фото, видео и документов, сколько места занимают файлы
//  вложений на телефоне, удаление всех файлов (сообщения остаются).
//  Зачем: Ф9b — настройки «как в WhatsApp» (Ф9c: «Данные и хранилище» — после вложений).
//  Связи: SettingsStorageScreen, ContactsStore (правила), MessagesStore (файлы), AutoDownloadRule.
//

import Foundation
import Observation

/// Модель «Данные и хранилище».
@MainActor
@Observable
final class SettingsStorageViewModel {
    /// Размер файлов на телефоне.
    private(set) var usedText = ""
    /// Вопрос «Удалить файлы?».
    var showsClearConfirmation = false
    /// Настройки «Общения» (правила).
    @ObservationIgnored private let contacts: ContactsStore
    /// История сообщений (файлы).
    @ObservationIgnored private let messages: MessagesStore

    /// Модель над настройками и историей.
    init(contacts: ContactsStore, messages: MessagesStore) {
        self.contacts = contacts
        self.messages = messages
        refresh()
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer) {
        self.init(contacts: container.communication.store, messages: container.messages.store)
    }

    /// Автозагрузка фото.
    var photos: AutoDownloadRule {
        get { contacts.autoDownloadPhotos }
        set { contacts.autoDownloadPhotos = newValue }
    }

    /// Автозагрузка видео.
    var videos: AutoDownloadRule {
        get { contacts.autoDownloadVideos }
        set { contacts.autoDownloadVideos = newValue }
    }

    /// Автозагрузка документов.
    var documents: AutoDownloadRule {
        get { contacts.autoDownloadDocuments }
        set { contacts.autoDownloadDocuments = newValue }
    }

    /// Пересчитать размер файлов.
    func refresh() {
        usedText = ByteCountFormatter.string(fromByteCount: Int64(messages.files?.totalSize() ?? 0), countStyle: .file)
    }

    /// Удалить все файлы вложений (у сообщений остаётся пузырь без файла).
    func clear() {
        messages.forgetLocalFiles()
        AppLog.shared.note(.talk, "вложения: файлы на телефоне удалены")
        refresh()
    }
}
