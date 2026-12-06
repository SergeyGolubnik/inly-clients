//
//  VideoNoteChatTests.swift
//  Inly · Тесты видеокружков в чате
//
//  Что делает: проверяет переключение режима кнопки записи коротким касанием (голос ↔ кружок, C-0054), строку ленты
//  с кружком (признак, квадрат 400×400, подпись «Видеосообщение»), обычное видео — не кружок, и отрисовку кружка.
//

import SwiftUI
import XCTest
@testable import GlassesVoice

/// Тесты экранов видеокружков.
@MainActor
final class VideoNoteChatTests: XCTestCase {
    /// Сервер «Общения».
    private var backend: FakeCommunicationBackend!
    /// Сервис «Общения».
    private var service: CommunicationService!
    /// Папка вложений теста.
    private var directory: URL!

    /// Контакт «Анна», которому пишем; режим кнопки — по умолчанию (голос).
    override func setUp() async throws {
        UserDefaults.standard.removeObject(forKey: VideoNoteSettings.key)
        backend = FakeCommunicationBackend()
        let suite = "VideoNoteChatTests"
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        service = CommunicationService(backend: backend, store: ContactsStore(defaults: defaults))
        service.store.setLabel("Anna Petrova", for: "c1")
        backend.contactsList = [ContactRecord(id: "c1")]
        // Контакт в сторе: без него писать нельзя и кнопки записи нет.
        await service.refresh()
        directory = FileManager.default.temporaryDirectory.appendingPathComponent("VideoNoteChatTests-\(UUID().uuidString)")
    }

    /// Режим кнопки сбрасывается: тесты не зависят друг от друга.
    override func tearDown() async throws {
        UserDefaults.standard.removeObject(forKey: VideoNoteSettings.key)
        try? FileManager.default.removeItem(at: directory)
    }

    /// (а) Короткое касание голоса переключает кнопку на кружок и обратно; подсказка — про новый режим.
    func testShortVoiceTapSwitchesMode() {
        let model = chatModel()
        XCTAssertEqual(model.voiceControl?.videoMode, false)
        XCTAssertEqual(model.voiceControl?.modeLabel, L10n.Chat.videoNoteSwitchToVideo)

        // Короткое касание в режиме голоса: кружок вместо голосового.
        model.finishVoice()
        XCTAssertTrue(VideoNoteSettings.videoMode)
        XCTAssertEqual(model.videoNoteMode, true)
        XCTAssertEqual(model.voiceControl?.videoMode, true)
        XCTAssertEqual(model.voiceControl?.recordLabel, L10n.Chat.videoNoteRecord)
        XCTAssertEqual(model.notice, L10n.Chat.videoNoteRecord)

        // Ещё одно короткое касание: обратно на голосовое.
        model.finishVoice()
        XCTAssertFalse(VideoNoteSettings.videoMode)
        XCTAssertEqual(model.videoNoteMode, false)
        XCTAssertEqual(model.voiceControl?.videoMode, false)
        XCTAssertEqual(model.notice, L10n.Chat.voiceRecord)
    }

    /// Записи нет (отпустили раньше камеры или кружок уже ушёл) — режим и подсказка не меняются: касание жеста
    /// после автоматической отправки на пределе не переключает кнопку.
    func testFinishWithoutRecordingKeepsMode() {
        VideoNoteSettings.videoMode = true
        let model = chatModel()

        model.finishVideoNote()

        XCTAssertTrue(VideoNoteSettings.videoMode)
        XCTAssertEqual(model.videoNoteMode, true)
        XCTAssertNil(model.notice)
    }

    /// (б) Кружок в ленте: квадратное видео с признаком — строка кружка и подпись «Видеосообщение».
    func testRowMarksVideoNote() {
        var note = message(id: "m1", outgoing: false)
        note.attachment = ChatAttachment(kind: .video, mime: "video/mp4", size: 9, durationMs: 7_000, width: 400, height: 400,
                                         localFile: "n.mp4", videoNote: true)
        let row = ChatMessageRow(message: note, peerName: "Anna Petrova", replied: nil)
        XCTAssertTrue(row.isVideoNote)
        // Кружок в ленте: та же модель вложения, что у видео, и длительность в подписи.
        XCTAssertEqual(row.attachment?.detail, "0:07")
        XCTAssertEqual(note.attachment?.kindTitle, L10n.Chat.videoNoteLabel)
    }

    /// (б) Обычное видео (не квадрат или без признака) — не кружок, подпись — «Видео».
    func testRowKeepsPlainVideo() {
        var video = message(id: "m2", outgoing: true)
        video.attachment = ChatAttachment(kind: .video, mime: "video/mp4", size: 9, width: 640, height: 360, localFile: "v.mp4")
        let row = ChatMessageRow(message: video, peerName: "Anna Petrova", replied: nil)
        XCTAssertFalse(row.isVideoNote)
        XCTAssertEqual(video.attachment?.kindTitle, L10n.Chat.attachKindVideo)

        // Квадратное видео без признака — тоже обычное видео.
        var square = message(id: "m3", outgoing: false)
        square.attachment = ChatAttachment(kind: .video, mime: "video/mp4", size: 9, width: 400, height: 400, localFile: "s.mp4")
        XCTAssertFalse(ChatMessageRow(message: square, peerName: "Anna Petrova", replied: nil).isVideoNote)
    }

    /// Кружок в ленте собирается и рисуется: круг без файла (серый) не падает, сторона круга — 220 pt
    /// (слой кадра подменяется на `AVPlayerLayer` только при проигрывании).
    func testBubbleRenders() {
        let bubble = InlyVideoNoteBubble(fileURL: nil, thumbnail: nil, state: .ready, duration: "0:07",
                                         playLabel: L10n.Chat.videoNotePlay, pauseLabel: L10n.Chat.videoNotePause)
        let renderer = ImageRenderer(content: bubble)
        renderer.scale = 1
        let image = renderer.uiImage
        XCTAssertNotNil(image, "круг не нарисовался")
        XCTAssertEqual(image?.size.width, 220)
        XCTAssertEqual(image?.size.height, 220)
    }

    /// Модель чата с папкой вложений: кнопка записи и вложения доступны.
    private func chatModel() -> ContactChatViewModel {
        let files = AttachmentFiles(directory: directory)
        let messages = MessagesService(backend: FakeMessagesBackend(), store: MessagesStore(fileURL: nil, files: files))
        let model = ContactChatViewModel(contactID: "c1", service: service, messages: messages)
        model.media = ChatMediaContext(thumbnails: AttachmentThumbnails(files: files), player: VoicePlayer(),
                                       attachmentsAvailable: { true }, maxBytes: { 1_048_576 }, audioBusy: { false })
        return model
    }

    /// Сообщение чата теста.
    private func message(id: String, outgoing: Bool) -> ChatMessage {
        ChatMessage(id: id, clientID: nil, contactID: "c1", outgoing: outgoing, text: nil, replyTo: nil, createdAt: Date())
    }
}
