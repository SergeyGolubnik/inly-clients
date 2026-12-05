//
//  ChatMentionTests.swift
//  Inly · Тесты
//
//  Что делает: проверяет упоминания группы (C-0052): годные отрезки, сдвиг после обрезки, перенос при правке, отправку
//  (шифрованное `m`, открытый `mentions` с автором ответа) и приём у участника.
//  Зачем: неверный отрезок у получателя подсветил бы не то или вышел бы за строку; без `mentions` пуш не пробьёт «без звука».
//  Связи: ChatMention, MessagesService+Actions, SealedMessagesBackend; аналог Android — ChatMentionTest, MessageSenderTest.
//

import XCTest
@testable import GlassesVoice

/// Тесты упоминаний.
@MainActor
final class ChatMentionTests: XCTestCase {
    private let text = "Привет, @Боря и @Вера!"
    private let bob = ChatMention(memberID: "b", offset: 8, length: 5)
    private let vera = ChatMention(memberID: "v", offset: 16, length: 5)

    /// Годные — внутри текста, с «@», без пересечений, по порядку.
    func testValid() {
        let bad = [ChatMention(memberID: "x", offset: 0, length: 3), ChatMention(memberID: "y", offset: 20, length: 9),
                   ChatMention(memberID: "z", offset: 9, length: 2), ChatMention(memberID: "w", offset: 8, length: 1)]
        XCTAssertEqual(ChatMention.valid(text, [vera] + bad + [bob]), [bob, vera])
        XCTAssertEqual(ChatMention.valid(nil, [bob]), [])
    }

    /// Сдвиг после обрезки и перенос при правке; эмодзи до упоминания считаются в UTF-16.
    func testShiftAndCarry() {
        XCTAssertEqual(ChatMention.leadingTrim("  \n@Боря"), 3)
        XCTAssertEqual(ChatMention.shifted([ChatMention(memberID: "b", offset: 10, length: 5)], by: 2), [bob])
        XCTAssertEqual(ChatMention.carried(old: text, new: "@Вера, а @Боря?", [bob]), [ChatMention(memberID: "b", offset: 9, length: 5)])
        XCTAssertEqual(ChatMention.carried(old: text, new: "никого", [bob, vera]), [])
        XCTAssertEqual(ChatMention.valid("👍 @Боря", [ChatMention(memberID: "b", offset: 3, length: 5)]).count, 1)
    }

    /// Отправка в группу: сдвиг на обрезку, открытый список — упомянутый и автор ответа; в личном чате — без упоминаний.
    func testSendGroupMentions() async throws {
        let backend = FakeMessagesBackend()
        let service = MessagesService(backend: backend, store: MessagesStore(fileURL: nil))
        let group = GroupChat.key("11111111-1111-1111-1111-111111111111")
        var quoted = ChatMessage(id: "q1", clientID: nil, contactID: group, outgoing: false, text: "Вопрос", createdAt: Date())
        quoted.senderMemberID = "m-vera"
        service.store.insert(quoted)

        _ = await service.send(text: "  @Боря, глянь", to: group, replyTo: "q1",
                               mentions: [ChatMention(memberID: "m-bob", offset: 2, length: 5)])
        let request = try XCTUnwrap(backend.sent.last)
        XCTAssertEqual(request.mentions, [ChatMention(memberID: "m-bob", offset: 0, length: 5)])
        XCTAssertEqual(request.body["mentions"] as? [String], ["m-bob", "m-vera"])
        XCTAssertEqual(service.store.messages(for: group).last?.mentions, [ChatMention(memberID: "m-bob", offset: 0, length: 5)])

        let contact = "5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f"
        _ = await service.send(text: "@Боря", to: contact, mentions: [ChatMention(memberID: "m-bob", offset: 0, length: 5)])
        XCTAssertNil(backend.sent.last?.body["mentions"])
        XCTAssertEqual(backend.sent.last?.mentions, [])
    }
}
