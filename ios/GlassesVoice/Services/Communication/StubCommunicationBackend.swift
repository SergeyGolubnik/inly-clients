//
//  StubCommunicationBackend.swift
//  Inly · Общение: сервер без сети (DEBUG)
//
//  Что делает: сервер «Общения» без сети для `-stubBackend` — пустые контакты, недавние и блоки; действия, которым
//  нужен настоящий сервер (приглашение, погашение, ссылка), отвечают «нет сети».
//  Зачем: Ф6 (12.10): в заглушке звонки включены, как на проде, — вкладка «Общение» без этой заглушки показывала
//  «Не удалось загрузить контакты»; UI-тесты, снимки RTL (ar/he) и скриншоты видят пустое состояние, как у нового
//  пользователя, и не ходят в прод.
//  Связи: CommunicationBackendProviding, AppContainer (`-stubBackend`), StubBillingBackend.
//

#if DEBUG
import Foundation

/// Сервер «Общения» без сети (DEBUG).
final class StubCommunicationBackend: CommunicationBackendProviding {
    /// Приглашение без сервера не создаётся.
    func createInvite(label: String?) async throws -> InviteTicket {
        throw CallFailure.network("stub")
    }

    /// Ссылка без сервера не читается.
    func link(code: String) async throws -> LinkInfo {
        throw CallFailure.network("stub")
    }
    /// Приглашения без сервера не создаются и не читаются; список — пара кодов, как у вернувшегося пользователя.
    func listInvites() async throws -> [ActiveInvite] {
        let now = Date()
        return [ActiveInvite(code: "7K2M9QXA", displayCode: "7K2M-9QXA", url: URL(string: "https://inly.chat/c/7K2M9QXA")!,
                             createdAt: now.addingTimeInterval(-3_600), expiresAt: now.addingTimeInterval(72 * 3_600), label: "Anya"),
                ActiveInvite(code: "4PNB7TCD", displayCode: "4PNB-7TCD", url: URL(string: "https://inly.chat/c/4PNB7TCD")!,
                             createdAt: now.addingTimeInterval(-6 * 3_600), expiresAt: now.addingTimeInterval(66 * 3_600), label: nil)]
    }

    /// Погашение без сервера невозможно.
    func redeemInvite(code: String) async throws -> (contact: ContactRecord, fromLabel: String?) {
        throw CallFailure.network("stub")
    }

    /// Отзыв приглашения — ничего не делает.
    func revokeInvite(code: String) async throws {}

    /// Контактов нет (новый пользователь).
    func contacts() async throws -> [ContactRecord] { [] }

    /// «Без звука» без сервера — ответа нет (сервис меняет запись сам).
    func setContactMuted(id: String, muted: Bool) async throws -> ContactRecord? { nil }

    /// Удаление — ничего не делает.
    func deleteContact(id: String) async throws {}

    /// Блок — ничего не делает.
    func setContactBlocked(id: String, blocked: Bool) async throws {}

    /// Блок гостя — ничего не делает.
    func blockCallPeer(callID: String) async throws {}

    /// Заблокированных нет.
    func blocks() async throws -> [BlockRecord] { [] }

    /// Снятие блока — ничего не делает.
    func unblock(id: String) async throws {}

}
#endif
