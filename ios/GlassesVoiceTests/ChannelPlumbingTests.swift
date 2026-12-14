import XCTest
@testable import GlassesVoice

final class ChannelPlumbingTests: XCTestCase {
    private let groupID = "ABCDEF12-3456-7890-ABCD-EF1234567890"

    func testChannelGroupFromJSON() throws {
        let group = try XCTUnwrap(ChatGroup(json: [
            "id": groupID, "my_member_id": groupID, "my_role": "subscriber", "kind": "channel",
            "comments": true, "subscriber_count": 137, "channel_ep": 4, "channel_rekey": true,
        ]))
        XCTAssertEqual(group.kind, .channel)
        XCTAssertTrue(group.isChannel)
        XCTAssertEqual(group.myRole, .subscriber)
        XCTAssertTrue(group.comments)
        XCTAssertEqual(group.subscriberCount, 137)
        XCTAssertEqual(group.channelEp, 4)
        XCTAssertTrue(group.channelRekey)
        XCTAssertEqual(try JSONDecoder().decode(ChatGroup.self, from: JSONEncoder().encode(group)), group)
    }

    func testLegacySnapshotDefaults() throws {
        let snapshot = Data("""
        {"id":"g","title":"Old group","myRole":"member","myMemberID":"m","joinApproval":true,
         "muted":false,"memberCount":3,"createdAt":0,"disappearS":86400,"disappearBy":"m"}
        """.utf8)
        let group = try JSONDecoder().decode(ChatGroup.self, from: snapshot)
        XCTAssertEqual(group.kind, .group)
        XCTAssertFalse(group.isChannel)
        XCTAssertFalse(group.comments)
        XCTAssertEqual(group.subscriberCount, 0)
        XCTAssertEqual(group.channelEp, 0)
        XCTAssertFalse(group.channelRekey)
        XCTAssertEqual(group.disappearS, 86400)
        XCTAssertEqual(group.disappearBy, "m")
    }

    func testUnknownWireKindDefaultsToGroup() throws {
        let group = try XCTUnwrap(ChatGroup(json: ["id": groupID, "my_member_id": groupID, "kind": "future"]))
        XCTAssertEqual(group.kind, .group)
    }

    func testOnlyAuthorsCanManage() {
        let subscriber = GroupRole(wire: "subscriber")
        XCTAssertEqual(subscriber, .subscriber)
        XCTAssertFalse(subscriber.canManage)
        XCTAssertFalse(GroupRole.member.canManage)
        XCTAssertTrue(GroupRole.owner.canManage)
        XCTAssertTrue(GroupRole.admin.canManage)
    }

    func testChannelDeviceFrames() {
        XCTAssertEqual(DeviceChannelEvent.parse(["type": "channel_post", "group_id": groupID, "seq": 1]),
                       .channelPost(groupID: groupID.lowercased()))
        XCTAssertEqual(DeviceChannelEvent.parse(["type": "channel_key_needed", "group_id": groupID]),
                       .channelKeyNeeded(groupID: groupID.lowercased()))
        XCTAssertNil(DeviceChannelEvent.parse(["type": "channel_post"]))
    }

    func testChannelPushKinds() {
        for (wire, kind): (String, ChannelPush.Kind) in [
            ("channel_post", .post), ("channel_comment", .comment), ("channel_key_needed", .keyNeeded),
        ] {
            let push = ChannelPush.from(["inly": ["kind": wire, "group_id": groupID]])
            XCTAssertEqual(push, ChannelPush(kind: kind, groupID: groupID.lowercased()))
        }
        XCTAssertTrue(PushProfile.caps.contains("channels"))
    }

    func testChannelPushRejectsUnrelatedAndInvalidPayloads() {
        XCTAssertNil(ChannelPush.from(["inly": ["kind": "group_call", "group_id": groupID]]))
        XCTAssertNil(ChannelPush.from(["inly": ["kind": "channel_post", "group_id": "invalid"]]))
        XCTAssertNil(ChannelPush.from(["inly": ["kind": "channel_post"]]))
        XCTAssertNil(ChannelPush.from([:]))
    }

    func testChannelFailureCodes() {
        XCTAssertEqual(GroupFailure(code: "channel_needs_update"), .needsUpdate)
        XCTAssertEqual(GroupFailure(code: "channel_epoch_stale"), .noKey)
        XCTAssertEqual(GroupFailure(code: "channel_comments_off"), .commentsOff)
        XCTAssertEqual(GroupFailure(code: "channels_off"), .unavailable)
        XCTAssertEqual(GroupFailure(code: "channel_post_not_found"), .notFound)
    }

    @MainActor
    func testChannelDeviceEventsReachTheirHandlers() {
        let service = MessagesService(backend: FakeMessagesBackend(), store: MessagesStore(fileURL: nil))
        var posts: [String] = []
        var requests: [String] = []
        service.onChannelPost = { posts.append($0) }
        service.onChannelKeyNeeded = { requests.append($0) }
        service.handle(.channelPost(groupID: "posts"))
        service.handle(.channelKeyNeeded(groupID: "keys"))
        XCTAssertEqual(posts, ["posts"])
        XCTAssertEqual(requests, ["keys"])
    }

    @MainActor
    func testCreateChannelSendsKindAndContacts() async throws {
        let backend = RecordingGroupsBackend()
        let service = GroupsService(backend: backend, engine: nil, fileURL: nil, newID: { "client-id" })
        let created = try await service.createChannel(title: "News", contactIDs: ["contact-id"])
        let request = try XCTUnwrap(backend.calls.first)
        XCTAssertEqual(created, "channel-id")
        XCTAssertEqual(request.method, "POST")
        XCTAssertEqual(request.path, "v1/groups")
        XCTAssertEqual(request.body?["kind"] as? String, "channel")
        XCTAssertEqual(request.body?["title"] as? String, "News")
        XCTAssertEqual(request.body?["client_id"] as? String, "client-id")
        XCTAssertEqual(request.body?["member_contact_ids"] as? [String], ["contact-id"])
    }

    @MainActor
    func testSetCommentsSendsPatch() async throws {
        let backend = RecordingGroupsBackend()
        let service = GroupsService(backend: backend, engine: nil, fileURL: nil)
        try await service.setComments("channel-id", false)
        let request = try XCTUnwrap(backend.calls.first)
        XCTAssertEqual(request.method, "PATCH")
        XCTAssertEqual(request.path, "v1/groups/channel-id")
        XCTAssertEqual(request.body?["comments"] as? Bool, false)
    }
}

@MainActor
private final class RecordingGroupsBackend: GroupsBackend {
    private(set) var calls: [(method: String, path: String, body: [String: Any]?)] = []

    func list() async throws -> [String] { [] }

    func get(_ id: String) async throws -> GroupEntry {
        let group = try XCTUnwrap(ChatGroup(json: ["id": id, "my_member_id": "member-id", "kind": "channel"]))
        return GroupEntry(group: group, members: [])
    }

    func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] {
        calls.append((method, path, body))
        if method == "POST" { return ["group": ["id": "channel-id", "my_member_id": "member-id", "kind": "channel"]] }
        return [:]
    }
}
