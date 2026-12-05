//
//  LinkPreviewDrafts.swift
//  Inly · Превью ссылок
//
//  Что делает: строит черновик превью для текста в поле ввода — первая ссылка, загрузка страницы, картинка JPEG
//  в папке вложений — с учётом настройки «Превью ссылок»; помнит последний результат по ссылке и убирает файл
//  брошенной картинки. Хранит саму настройку (локально, по умолчанию включена).
//  Зачем: поле ввода показывает плашку превью до отправки, а отправка берёт готовое (ADR-073: не успело — без превью).
//  Связи: LinkPreviewLoading, AttachmentPreparer.linkImage; пользуется экран чата; аналог Android — LinkPreviewDrafts.kt.
//

import Foundation

/// Черновик превью для поля ввода: превью (`image` — есть картинка) и картинка, готовая к отправке вложением.
struct LinkPreviewDraft: Equatable {
    /// Превью.
    var preview: LinkPreview
    /// Картинка превью (файл в папке вложений); nil — без картинки.
    var image: ChatAttachment?
}

/// Настройка «Превью ссылок» (C-0053): локальная, ключ как на Android.
enum LinkPreviewSettings {
    /// Ключ в UserDefaults.
    static let key = "messages.linkPreviews"

    /// Строить превью при отправке; нет записи — включено.
    static var enabled: Bool {
        get { UserDefaults.standard.object(forKey: key) as? Bool ?? true }
        set { UserDefaults.standard.set(newValue, forKey: key) }
    }
}

/// Черновики превью ссылок.
@MainActor
final class LinkPreviewDrafts {
    private let loader: LinkPreviewLoading
    private let prepare: (Data) throws -> ChatAttachment
    private let isEnabled: () -> Bool
    private let removeFile: (String) -> Void
    /// Последняя ссылка и её черновик (nil — не вышло): тот же текст не грузится заново.
    private var last: (url: String, draft: LinkPreviewDraft?)?

    init(loader: LinkPreviewLoading, prepare: @escaping (Data) throws -> ChatAttachment,
         isEnabled: @escaping () -> Bool = { LinkPreviewSettings.enabled }, removeFile: @escaping (String) -> Void = { _ in }) {
        self.loader = loader
        self.prepare = prepare
        self.isEnabled = isEnabled
        self.removeFile = removeFile
    }

    /// Ссылка, для которой будет строиться превью в `text`; выключено или ссылки нет — nil.
    func link(in text: String) -> String? {
        isEnabled() ? LinkPreview.firstLink(text) : nil
    }

    /// Черновик превью для `text`; выключено, ссылки нет или страница без заголовка — nil.
    func build(_ text: String) async -> LinkPreviewDraft? {
        guard let url = link(in: text) else { return nil }
        if let last, last.url == url { return last.draft }
        let loaded = await loader.load(url)
        let image = loaded?.image.flatMap { try? prepare($0) }
        let draft = loaded.map { loaded -> LinkPreviewDraft in
            var preview = loaded.preview
            preview.image = image != nil
            return LinkPreviewDraft(preview: preview, image: image)
        }
        if let old = last?.draft { discard(old) }
        last = (url, draft)
        return draft
    }

    /// Черновик ушёл с сообщением: файл картинки теперь принадлежит сообщению.
    func consumed(_ draft: LinkPreviewDraft) {
        if last?.draft == draft { last = nil }
    }

    /// Черновик брошен (крестик, текст без ссылки, выход из чата): файл картинки убирается.
    func discard(_ draft: LinkPreviewDraft) {
        if last?.draft == draft { last = nil }
        if let file = draft.image?.localFile { removeFile(file) }
    }
}
