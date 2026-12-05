//
//  InviteLinkParser.swift
//  Inly · Сервисы / Общение
//
//  Что делает: узнаёт код ссылки «Общения» в Universal Link `https://inly.chat/c/<код>`, в запасной схеме
//  `inly://c/<код>` и в ручном вводе «XXXX-XXXX»; код ссылки группы — в `https://inly.chat/g/<код>` и
//  `inly://g/<код>` (C-0051); код приводится как на
//  сервере (`backend/lib/invite-code.mjs`: base32 Крокфорда, 8 символов, O → 0, I/L → 1).
//  Зачем: одна ссылка = страница в браузере и вход в приложение (план §3 «Ссылки»); звонок это или приглашение,
//  приложение узнаёт у сервера (`GET /v1/links/:code`) — по виду ссылки их не различить.
//  Связи: GlassesVoiceApp (`onOpenURL`, `onContinueUserActivity`), AppNavigation (`pendingLinkCode`), QRScanViewModel
//  (QR и ручной ввод); InviteLinkParserTests.
//

import Foundation

/// Разбор ссылок и кодов «Общения».
enum InviteLinkParser {
    /// Хосты ссылок (Universal Links, `applinks:` в entitlements): с 2.0 — только новый домен (владелец 12.10).
    static let hosts: Set<String> = ["inly.chat", "www.inly.chat"]
    /// Путь ссылки: `/c/<код>`.
    static let pathPrefix = "c"
    /// Путь ссылки группы: `/g/<код>` (C-0051).
    static let groupPathPrefix = "g"
    /// Алфавит кода (base32 Крокфорда без I, L, O, U).
    static let alphabet = Set("0123456789ABCDEFGHJKMNPQRSTVWXYZ")
    /// Длина кода.
    static let codeLength = 8

    /// Код из ссылки (https на наших хостах или `inly://c/<код>`); чужая ссылка — `nil`.
    static func code(from url: URL) -> String? { segment(from: url, name: pathPrefix) }

    /// Код из ссылки группы (`https://inly.chat/g/<код>` или `inly://g/<код>`, C-0051); чужая ссылка — `nil`.
    static func groupCode(from url: URL) -> String? { segment(from: url, name: groupPathPrefix) }

    /// Код из ссылки с сегментом пути (`c` — приглашение «Общения», `g` — группа).
    private static func segment(from url: URL, name: String) -> String? {
        // Схема ссылки.
        let scheme = url.scheme?.lowercased()
        if scheme == PushLink.urlScheme {
            // `inly://<сегмент>/<код>`: хост — сегмент, код — первый компонент пути.
            guard url.host()?.lowercased() == name else { return nil }
            return url.pathComponents.dropFirst().first.flatMap(normalize)
        }
        guard scheme == "https", let host = url.host()?.lowercased(), hosts.contains(host) else { return nil }
        // Компоненты пути без «/».
        let parts = url.pathComponents.filter { $0 != "/" }
        guard parts.count == 2, parts[0].lowercased() == name else { return nil }
        return normalize(parts[1])
    }

    /// Код из текста: ссылка целиком или ручной ввод «XXXX-XXXX» (QR со ссылкой, поле «Ввести код»).
    static func code(fromText text: String) -> String? {
        // Текст без пробелов по краям.
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if let url = URL(string: trimmed), url.scheme != nil { return code(from: url) }
        return normalize(trimmed)
    }

    /// Код как на сервере: заглавные, без пробелов и дефисов, O → 0, I/L → 1; не код — `nil`.
    static func normalize(_ value: String) -> String? {
        // Очищенный ввод.
        let mapped = value.uppercased()
            .filter { !$0.isWhitespace && $0 != "-" }
            .map { (char: Character) -> Character in
                switch char {
                case "O": return "0"
                case "I", "L": return "1"
                default: return char
                }
            }
        guard mapped.count == codeLength, mapped.allSatisfy(alphabet.contains) else { return nil }
        return String(mapped)
    }

    /// Код для глаз: «ABCD-EFGH».
    static func display(_ code: String) -> String {
        guard code.count == codeLength else { return code }
        return "\(code.prefix(codeLength / 2))-\(code.suffix(codeLength / 2))"
    }
}
