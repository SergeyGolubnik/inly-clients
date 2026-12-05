//
//  ChatPrivacyViewModel.swift
//  Inly · Контакт · Модель «Конфиденциальность в чатах»
//
//  Что делает: «Время посещения и „в сети“» и «Отчёты о прочтении» с сервера (`/v1/messages/settings`): загрузка,
//  переключение сразу на экране, при сбое — откат и текст ошибки.
//  Зачем: 2.0-B, Ф9c — настройки «как в WhatsApp» (вопрос 26, «да» 12.10: обе взаимные, сервер готов с Ф8).
//  Связи: MessagesBackendProviding (privacy, setPrivacy), MessagePrivacy, ChatPrivacyScreen; ChatPrivacyViewModelTests.
//

import Foundation
import Observation

/// Модель экрана «Конфиденциальность в чатах».
@MainActor
@Observable
final class ChatPrivacyViewModel {
    /// Настройки с сервера; nil — ещё не загружены.
    private(set) var privacy: MessagePrivacy?
    /// Ошибка загрузки или сохранения; nil — нет.
    private(set) var errorText: String?

    /// Сервер сообщений.
    @ObservationIgnored private let backend: any MessagesBackendProviding
    /// Журнал.
    @ObservationIgnored private let log = AppLog.shared

    /// Модель над сервером сообщений.
    init(backend: any MessagesBackendProviding) {
        self.backend = backend
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer) {
        self.init(backend: container.messages.backend)
    }

    /// Переключатели доступны (настройки загружены).
    var isReady: Bool { privacy != nil }

    /// «Время посещения и „в сети“» включено.
    var lastSeen: Bool { privacy?.lastSeen ?? true }

    /// «Отчёты о прочтении» включены.
    var readReceipts: Bool { privacy?.readReceipts ?? true }

    /// «Превью ссылок» включено (C-0053): локальная настройка телефона, сервер её не знает.
    private(set) var linkPreviews = LinkPreviewSettings.enabled

    /// Загрузить настройки (появление, «Повторить»).
    func load() async {
        do {
            privacy = try await backend.privacy()
            errorText = nil
        } catch {
            errorText = L10n.Communication.settingsPrivacyFailed
            log.note(.talk, "конфиденциальность: настройки не загрузились")
        }
    }

    /// Переключить «Время посещения и „в сети“».
    func setLastSeen(_ on: Bool) async {
        await update(readReceipts: nil, lastSeen: on)
    }

    /// Переключить «Отчёты о прочтении».
    func setReadReceipts(_ on: Bool) async {
        await update(readReceipts: on, lastSeen: nil)
    }

    /// Переключить «Превью ссылок» (C-0053): локально, без сервера — ссылку открывает сам телефон.
    func setLinkPreviews(_ on: Bool) {
        LinkPreviewSettings.enabled = on
        linkPreviews = on
        log.note(.talk, "превью ссылок: \(on ? "вкл" : "выкл")")
    }

    /// Показать новое значение сразу, записать на сервер; сбой — вернуть прежнее.
    private func update(readReceipts: Bool?, lastSeen: Bool?) async {
        guard let previous = privacy else { return }
        privacy = MessagePrivacy(readReceipts: readReceipts ?? previous.readReceipts, lastSeen: lastSeen ?? previous.lastSeen)
        do {
            privacy = try await backend.setPrivacy(readReceipts: readReceipts, lastSeen: lastSeen)
            errorText = nil
            log.note(.talk, "конфиденциальность: прочтение \(privacy?.readReceipts == true ? "вкл" : "выкл"), в сети \(privacy?.lastSeen == true ? "вкл" : "выкл")")
        } catch {
            privacy = previous
            errorText = L10n.Communication.settingsPrivacyFailed
        }
    }
}
