//
//  CommunicationPreviewData.swift
//  Inly · Общение · Превью
//
//  Что делает: демо-данные «Общения» для превью: два контакта с метками, недавние звонки, гость в блоке.
//  Зачем: превью вкладки, карточки контакта и «Заблокированных» без сети (ADR-0009: превью не ходят в сеть).
//  Связи: CommunicationService.loadDemo, ContactsStore, превью экранов «Общения».
//

#if DEBUG
import Foundation

/// Демо-данные «Общения».
@MainActor
enum CommunicationPreviewData {
    /// Контакт по полям сервера: id и «был(а) в сети» (у json-инициализатора обязателен только id).
    private static func contact(_ id: String, seen: Date?) -> ContactRecord {
        guard let record = ContactRecord(json: ["id": id, "peer_last_seen_at": (seen?.timeIntervalSince1970 as Any) ?? NSNull()])
        else { fatalError("превью: контакт без id") }
        return record
    }

    /// Контакт «Анна» (была недавно).
    static let anna = contact("5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f", seen: Date())
    /// Контакт «Mark» (давно не в сети).
    static let mark = contact("6a1d2e3f-4b5c-4d6e-9f70-8b9c0d1e2f3a", seen: Date(timeIntervalSinceNow: -30 * 24 * 3600))
    /// Метки контактов.
    static let labels: [String: String] = [anna.id: "Anna Petrova", mark.id: "Mark"]
    /// Недавние звонки.
    static let recent: [RecentCall] = [
        RecentCall(id: "0b8f3c1a-2d4e-4f60-9a7b-8c9d0e1f2a3b", outgoing: true, viaLink: false, contactID: anna.id,
                   createdAt: Date(timeIntervalSinceNow: -3600), answeredAt: Date(timeIntervalSinceNow: -3590),
                   endedAt: Date(timeIntervalSinceNow: -3405), endReason: .hangupCaller),
        RecentCall(id: "1c9a4d2b-3e5f-4a71-8b2c-9d0e1f2a3b4c", outgoing: true, viaLink: true, createdAt: Date(timeIntervalSinceNow: -86400),
                   endReason: .waitTimeout),
    ]
    /// Гость по ссылке в блоке на 24 ч.
    static let blocks = [BlockRecord(id: "9c1d2e3f-4a5b-4c6d-8e7f-9a0b1c2d3e4f", kind: .guest, createdAt: Date(timeIntervalSinceNow: -600),
                                     expiresAt: Date(timeIntervalSinceNow: 86_000))]

    /// Строки контактов для превью подвью.
    static var contactRows: [ContactRowModel] {
        [anna, mark].map { ContactRowModel(contact: $0, label: labels[$0.id]) }
    }

    /// Заполняет сервис «Общения» контейнера превью демо-данными.
    static func fill(_ service: CommunicationService) {
        for (id, label) in labels { service.store.setLabel(label, for: id) }
        service.loadDemo(contacts: [anna, mark], recent: recent, blocks: blocks)
    }
}
#endif
