//
//  VideoNoteTests.swift
//  Inly · Тесты видеокружков
//
//  Что проверяет: `vn` в содержимом конверта (как у Android), кружок — только квадратное видео, `video_note` в пакете
//  истории, старая запись истории без поля читается (C-0054, ADR-074).
//

import XCTest
@testable import GlassesVoice

final class VideoNoteTests: XCTestCase {
    /// `vn` пишется и читается; без поля — nil; кривое — не роняет сообщение.
    func testContentCarriesVideoNote() throws {
        let json = String(decoding: try JSONEncoder().encode(E2eContent(videoNote: true)), as: UTF8.self)
        XCTAssertTrue(json.contains("\"vn\":true"))
        XCTAssertEqual(try JSONDecoder().decode(E2eContent.self, from: Data(json.utf8)).videoNote, true)
        // Android пишет то же; старые сборки поля не пишут.
        XCTAssertNil(try JSONDecoder().decode(E2eContent.self, from: Data(#"{"v":1,"text":"x"}"#.utf8)).videoNote)
        XCTAssertNil(try JSONDecoder().decode(E2eContent.self, from: Data(#"{"v":1,"vn":"да"}"#.utf8)).videoNote)
        XCTAssertFalse(String(decoding: try JSONEncoder().encode(E2eContent(text: "x")), as: UTF8.self).contains("vn"))
    }

    /// Кружок — признак и квадратное видео; квадратное фото или неквадратное видео — нет.
    func testOnlySquareVideoIsNote() {
        var note = ChatAttachment(kind: .video, mime: "video/mp4", size: 1, width: 400, height: 400, videoNote: true)
        XCTAssertTrue(note.isVideoNote)
        note.height = 300
        XCTAssertFalse(note.isVideoNote)
        XCTAssertFalse(ChatAttachment(kind: .image, mime: "image/jpeg", size: 1, width: 400, height: 400, videoNote: true).isVideoNote)
        XCTAssertFalse(ChatAttachment(kind: .video, mime: "video/mp4", size: 1, width: 400, height: 400).isVideoNote)
    }

    /// Пакет истории: `video_note` у кружка, у обычного видео поля нет; чтение возвращает признак.
    func testHistoryPackageKeepsVideoNote() throws {
        let note = ChatAttachment(kind: .video, mime: "video/mp4", size: 9, width: 400, height: 400, videoNote: true)
        var message = ChatMessage(id: "m1", clientID: nil, contactID: "c1", outgoing: true, text: nil, replyTo: nil, forwarded: false,
                                  createdAt: Date(timeIntervalSince1970: 1), editedAt: nil, deleted: false, deliveredAt: nil,
                                  readAt: nil, reactionMine: nil, reactionPeer: nil, delivery: .sent, failureCode: nil, seq: nil,
                                  attachment: note)
        let object = HistoryUploader.json(message)
        XCTAssertEqual((object["attachment"] as? [String: Any])?["video_note"] as? Bool, true)
        XCTAssertEqual(HistoryReader.message(object, contactID: "c1")?.attachment?.isVideoNote, true)
        message.attachment?.videoNote = nil
        XCTAssertNil((HistoryUploader.json(message)["attachment"] as? [String: Any])?["video_note"])
    }

    /// Запись истории (JSON `ChatMessage`) без поля `videoNote` читается — поле необязательное.
    func testStoredAttachmentWithoutFieldDecodes() throws {
        let old = #"{"kind":"video","mime":"video/mp4","size":5,"available":false,"transfer":"idle","progress":0}"#
        let attachment = try JSONDecoder().decode(ChatAttachment.self, from: Data(old.utf8))
        XCTAssertNil(attachment.videoNote)
        XCTAssertFalse(attachment.isVideoNote)
    }
}
