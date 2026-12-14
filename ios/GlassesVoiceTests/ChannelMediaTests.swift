//
//  ChannelMediaTests.swift
//  Inly · Тесты · Каналы
//
//  Что проверяет: вложение поста канала (C-0073 Ф5.1) — загрузка частями в группу, скачивание один раз на диск,
//  без ключа — нет, чужой путь — нет.
//

import XCTest
@testable import GlassesVoice

@MainActor
final class ChannelMediaTests: XCTestCase {
    private let group = "11111111-1111-1111-1111-111111111111"

    func testUploadAndMedia() async throws {
        let secure = InMemorySecureStore()
        let server = FakeChannelAttachments()
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let service = ChannelService(backend: HTTPChannelsBackend { nil },
                                     groups: GroupsService(backend: FakeGroupsServer(), engine: nil, fileURL: nil),
                                     keys: ChannelKeyChannel(store: ChannelKeyStore(secure: InMemorySecureStore())),
                                     store: ChannelPostStore(directory: nil), secure: secure)
        service.attachments = server
        service.mediaDirectory = dir

        let photo = FileManager.default.temporaryDirectory.appendingPathComponent("photo-\(UUID().uuidString).jpg")
        try Data((0..<10).map { UInt8($0) }).write(to: photo)
        let id = try await service.uploadAttachment(group, file: photo, mime: "image/jpeg")
        XCTAssertEqual(id, "slot-1")
        XCTAssertEqual(server.created.first?.contactID, GroupChat.key(group))
        XCTAssertEqual(server.created.first?.attachment.kind, .image)
        XCTAssertEqual(server.parts, [4, 4, 2])

        let fileID = "abcdef01-0000"
        server.files[fileID] = Data([1, 2, 3])
        let noKey = await service.media(fileID)
        XCTAssertNil(noKey)
        secure.set(#"{"id":"abcdef01-0000","key":"a2V5","mime":"image/jpeg","size":3,"chunk":4}"#, for: "e2e.att.\(fileID)")
        let file = await service.media(fileID)
        XCTAssertEqual(file.flatMap { try? Data(contentsOf: $0) }, Data([1, 2, 3]))
        server.files[fileID] = nil
        let again = await service.media(fileID)
        XCTAssertEqual(again, file)
        let evil = await service.media("../evil")
        XCTAssertNil(evil)
    }
}

private final class FakeChannelAttachments: ChannelAttachmentsBackend {
    var created: [AttachmentUpload] = []
    var parts: [Int] = []
    var files: [String: Data] = [:]
    private var expected = 0
    private var received = 0

    func createAttachment(_ upload: AttachmentUpload) async throws -> AttachmentSlot {
        created.append(upload)
        expected = upload.attachment.size
        return AttachmentSlot(id: "slot-\(created.count)", partBytes: 4)
    }

    func uploadAttachmentPart(id: String, index: Int, data: Data) async throws -> Bool {
        parts.append(data.count)
        received += data.count
        return received >= expected
    }

    func downloadAttachment(id: String) async throws -> Data {
        guard let data = files[id] else { throw GroupFailure.other }
        return data
    }
}
