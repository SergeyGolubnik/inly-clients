import Foundation

/// APNs-сигнал канала (C-0073, protocol/push.md).
struct ChannelPush: Equatable {
    enum Kind: String {
        case post = "channel_post"
        case comment = "channel_comment"
        case keyNeeded = "channel_key_needed"
    }

    let kind: Kind
    let groupID: String

    static func from(_ userInfo: [AnyHashable: Any]) -> ChannelPush? {
        guard let payload = userInfo["inly"] as? [String: Any],
              let wireKind = payload["kind"] as? String, let kind = Kind(rawValue: wireKind),
              let rawID = payload["group_id"] as? String, let id = UUID(uuidString: rawID) else { return nil }
        return ChannelPush(kind: kind, groupID: id.uuidString.lowercased())
    }
}

/// Передаёт пуш делегата обработчику каналов из контейнера приложения.
@MainActor
enum ChannelPushRouter {
    static var handler: ((ChannelPush) async -> Void)?
}