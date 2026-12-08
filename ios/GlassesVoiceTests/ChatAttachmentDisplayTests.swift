//
//  ChatAttachmentDisplayTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: отображение вложений (Ф9b) — длительность и размер, состояние пузыря (готово, скачать, передаётся,
//  недоступно), пропорции кадра, превью чата и цитата для сообщения без текста, правила автозагрузки по умолчанию.
//  Зачем: пузырь, превью и «Данные и хранилище» показывают вложение одинаково (вопрос 20, план 2026-10-16-attachments).
//  Связи: ChatAttachment+Display, ChatMessageRow, ContactRowModel, AutoDownloadRule, ContactsStore.
//

import XCTest
@testable import GlassesVoice

/// Тесты отображения вложений.
@MainActor
final class ChatAttachmentDisplayTests: XCTestCase {
    /// Длительность и размер; состояние по файлу, серверу и передаче; пропорции.
    func testDetailStateAndAspect() {
        XCTAssertEqual(ChatAttachment.duration(7_400), "0:07")
        XCTAssertEqual(ChatAttachment.duration(754_000), "12:34")
        var photo = ChatAttachment(kind: .image, mime: "image/jpeg", size: 2048, width: 400, height: 300, available: true)
        XCTAssertEqual(photo.displayState, .download)
        XCTAssertEqual(photo.model.aspect ?? 0, 4.0 / 3.0, accuracy: 0.001)
        XCTAssertEqual(photo.model.title, L10n.Chat.attachKindPhoto)
        photo.transfer = .downloading
        XCTAssertEqual(photo.displayState, .transferring(nil))
        photo.transfer = .idle
        photo.localFile = "a.jpg"
        XCTAssertEqual(photo.displayState, .ready)
        XCTAssertEqual(photo.model.actionLabel, L10n.Chat.attachOpen)
        let gone = ChatAttachment(kind: .file, mime: "application/pdf", name: "Report.pdf", size: 10)
        XCTAssertEqual(gone.displayState, .gone)
        XCTAssertEqual(gone.model.title, "Report.pdf")
        let voice = ChatAttachment(kind: .voice, mime: "audio/mp4", size: 900, durationMs: 3_000, localFile: "v.m4a")
        XCTAssertEqual(voice.detailText, "0:03")
        XCTAssertEqual(voice.model.actionLabel, L10n.Chat.voicePlay)
    }

    /// Сообщение без текста: превью чата и цитата — название вида; подпись — как текст.
    func testPreviewAndQuoteWithoutText() {
        let voice = ChatMessage(id: "m1", contactID: "c1", outgoing: true, createdAt: Date(),
                                attachment: ChatAttachment(kind: .voice, mime: "audio/mp4", size: 900, durationMs: 3_000))
        XCTAssertEqual(ContactRowModel.lastMessageText(voice), L10n.Chat.previewYou(L10n.Chat.attachKindVoice))
        let reply = ChatMessage(id: "m2", contactID: "c1", outgoing: false, text: "OK", replyTo: "m1", createdAt: Date())
        let row = ChatMessageRow(message: reply, peerName: "Anna", replied: voice)
        XCTAssertEqual(row.quoteText, L10n.Chat.attachKindVoice)
        let captioned = ChatMessageRow(message: ChatMessage(id: "m3", contactID: "c1", outgoing: false, text: "Look", createdAt: Date(),
                                                            attachment: ChatAttachment(kind: .image, mime: "image/jpeg", size: 1)),
                                       peerName: "Anna", replied: nil)
        XCTAssertEqual(captioned.text, "Look")
        XCTAssertEqual(captioned.attachmentKind, .image)
    }

    /// Строка таймера исчезающих в превью списка чатов (C-0068): её текст без «Вы: »; автор неизвестен — безлично.
    func testPreviewOfDisappearingServiceLine() {
        var off = ChatMessage(id: "s1", contactID: "c1", outgoing: true, createdAt: Date())
        off.disappearSet = 0
        XCTAssertEqual(ContactRowModel.lastMessageText(off), L10n.Chat.disappearOffYou)
        var on = ChatMessage(id: "s2", contactID: "c1", outgoing: false, createdAt: Date())
        on.disappearSet = DisappearTimer.week
        XCTAssertEqual(ContactRowModel.lastMessageText(on), L10n.Chat.disappearOnUnknown(L10n.Chat.disappearWeek))
    }

    /// Правила автозагрузки: по умолчанию фото — всегда, видео и документы — по Wi‑Fi, голосовые — всегда.
    func testAutoDownloadRules() throws {
        let defaults = try XCTUnwrap(UserDefaults(suiteName: "auto-download-\(UUID().uuidString)"))
        let store = ContactsStore(defaults: defaults)
        XCTAssertEqual(store.autoDownloadRule(for: .image), .always)
        XCTAssertEqual(store.autoDownloadRule(for: .video), .wifi)
        XCTAssertEqual(store.autoDownloadRule(for: .voice), .always)
        XCTAssertFalse(AutoDownloadRule.wifi.allows(onWiFi: false))
        XCTAssertTrue(AutoDownloadRule.wifi.allows(onWiFi: true))
        XCTAssertFalse(AutoDownloadRule.never.allows(onWiFi: true))
        store.autoDownloadDocuments = .never
        XCTAssertEqual(ContactsStore(defaults: defaults).autoDownloadDocuments, .never)
    }
}
