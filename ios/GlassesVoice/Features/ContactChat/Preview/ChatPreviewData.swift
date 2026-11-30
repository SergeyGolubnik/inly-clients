//
//  ChatPreviewData.swift
//  Inly · Экран контакта · Превью (DEBUG)
//
//  Что делает: демо-переписка с контактом «Анна» для превью и скриншотов: входящее, ответ с цитатой и
//  реакцией, прочитанное и доставленное; реплики — на языке интерфейса (L10n.Demo, 20.10: кадры магазина 2.1 на 21 языке).
//  Зачем: 2.0-B, Ф9 — превью экрана чата и пузыря без сети (ADR-0009: превью не ходят в сеть).
//  Связи: CommunicationPreviewData (контакт), MessagesStore, ContactChatScreen, ChatMessageView.
//

#if DEBUG
import Foundation

/// Демо-переписка.
@MainActor
enum ChatPreviewData {
    /// Id контакта переписки.
    static var contactID: String { CommunicationPreviewData.anna.id }

    /// Сообщения: старые сверху. Реплики — на языке интерфейса (20.10).
    static var messages: [ChatMessage] {
        let anna = contactID
        return [
            ChatMessage(id: "a1f0c2d3-0000-4000-8000-000000000001", contactID: anna, outgoing: false, text: L10n.Demo.chatPeerLine1,
                        createdAt: Date(timeIntervalSinceNow: -5400), readAt: Date(timeIntervalSinceNow: -5000)),
            ChatMessage(id: "a1f0c2d3-0000-4000-8000-000000000002", clientID: "c-2", contactID: anna, outgoing: true,
                        text: L10n.Demo.chatMyLine1, replyTo: "a1f0c2d3-0000-4000-8000-000000000001",
                        createdAt: Date(timeIntervalSinceNow: -4900), deliveredAt: Date(timeIntervalSinceNow: -4890),
                        readAt: Date(timeIntervalSinceNow: -4800), reactionPeer: "👍"),
            ChatMessage(id: "a1f0c2d3-0000-4000-8000-000000000003", contactID: anna, outgoing: false, text: L10n.Demo.chatPeerLine2,
                        createdAt: Date(timeIntervalSinceNow: -600)),
        ]
    }

    /// Заполняет историю сервиса сообщений демо-перепиской.
    static func fill(_ service: MessagesService) {
        for message in messages where service.store.message(id: message.id, contactID: message.contactID) == nil {
            service.store.insert(message)
        }
    }
}
#endif
