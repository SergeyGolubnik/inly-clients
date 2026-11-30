//
//  BackendSessionClient+ClientError.swift
//  Inly · Сервер Inly (iPhone и часы)
//
//  Что делает: `BackendSessionClient.ClientError` — ошибки клиента сервера с текстами для карточек ошибок и перевод
//  кодов сервера (`BackendErrorCode`) в тексты приложения.
//  Зачем: тексты — то, что видит пользователь (владелец, 19.09): бренд Inly, ничего о сервере, токене и адресе —
//  эти подробности остаются в журнале и, в DEBUG, в тексте «не авторизован» для владельца.
//  Связи: BackendSessionClient, BackendErrorCode, L10n.Backend (тексты отказов по кодам сервера).
//

import Foundation

/// Ошибки клиента сервера.
extension BackendSessionClient {
    /// Ошибка клиента сервера Inly.
    enum ClientError: LocalizedError {
        /// Сервер не узнал токен (401).
        case unauthorized
        /// `message` уже для пользователя: текст приложения для известного `code` сервера (см. `message(forCode:)`),
        /// иначе собственный текст сервера; пусто, если тела не было.
        case server(status: Int, message: String)
        /// Ответ не разобран.
        case badResponse
        /// Сеть недоступна; текст — для пользователя.
        case network(String)
        /// Тело запроса не кодируется в JSON (ошибка приложения, а не сервера; раньше уходил запрос без тела, ERR-0033).
        case invalidRequest

        /// Текст для карточки ошибки.
        var errorDescription: String? {
            switch self {
            case .unauthorized:
                #if DEBUG
                return L10n.Backend.errorUnauthorizedDebug
                #else
                return Self.deviceNotRecognized
                #endif
            case .server(_, let message):
                // Код HTTP — только в журнале (владелец 19.10: без технической информации на экране).
                return message.isEmpty ? L10n.Backend.errorHttp : message
            case .badResponse:
                return L10n.Backend.errorBadResponse
            case .network(let text):
                return text
            case .invalidRequest:
                return L10n.Realtime.errorUnknown
            }
        }

        /// «Устройство не распознано» — для пользователя без подробностей.
        private static var deviceNotRecognized: String {
            L10n.Backend.errorDeviceNotRecognized
        }

        /// Постоянный `code`, который сервер присылает рядом с текстом ошибки (server/lib/*.mjs), → переведённый
        /// текст приложения. Для неизвестных кодов остаётся текст сервера (см. `perform`).
        static func message(forCode code: String) -> String? {
            BackendErrorCode(rawValue: code) == .unauthorized ? deviceNotRecognized : nil
        }
    }
}
