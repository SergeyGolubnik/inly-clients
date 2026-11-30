//
//  ClientConfig.swift
//  Inly · Конфиг сервера
//
//  Что делает: payload ответа `GET /v1/config` (ConfigPayload в `protocol/openapi.yaml`): ревизия, срок, адреса
//  серверов, флаги и пределы.
//  Зачем: адреса серверов, TURN, флаги и пределы приходят одним подписанным документом (C-0010, ADR-017, ADR-030).
//  Связи: ConfigVerifier (проверяет и разбирает), ServerDirectory, BackendFeatures(config:); Android — ConfigDto.kt.
//

#if !os(watchOS)
import Foundation

/// Проверенный конфиг сервера.
struct ClientConfig: Decodable, Equatable {
    /// Адрес сервера.
    struct Server: Decodable, Equatable {
        /// https-адрес без завершающего слэша.
        let url: String
        /// Метка пути: `direct` или `eu` (через Cloudflare).
        var region: String = ""
        /// Порядок перебора — меньше раньше.
        var priority: Int = 0

        /// Ключи JSON.
        private enum CodingKeys: String, CodingKey {
            /// Поля с тем же именем.
            case url, region, priority
        }

        /// Разбор с необязательными полями.
        init(from decoder: Decoder) throws {
            let c = try decoder.container(keyedBy: CodingKeys.self)
            url = try c.decode(String.self, forKey: .url)
            region = try c.decodeIfPresent(String.self, forKey: .region) ?? ""
            priority = try c.decodeIfPresent(Int.self, forKey: .priority) ?? 0
        }
    }

    /// Флаги функций.
    struct Features: Decodable, Equatable {
        /// Сообщения.
        var messages = false
        /// «Общение» и звонки.
        var calls = false
        /// Видеозвонки.
        var video = false
        /// Входящий через VoIP-пуш и CallKit.
        var callkit = false
        /// Вложения.
        var attachments = false
    }

    /// Пределы.
    struct Limits: Decodable, Equatable {
        /// Длина сообщения.
        var messageMaxChars = BackendFeatures.fallbackMessageMaxChars
        /// Файл вложения, байт.
        var attachmentMaxBytes = BackendFeatures.fallbackAttachmentMaxBytes
        /// Длина звонка, минут.
        var callMaxMinutes = 240
    }

    /// Ревизия списка серверов.
    let version: Int
    /// Когда подписан (unix-с); конфиг старше кэшированного не берётся.
    let issuedAt: Int
    /// До какого момента валиден (unix-с).
    let expiresAt: Int
    /// Адреса серверов.
    let servers: [Server]
    /// Флаги функций.
    var features = Features()
    /// Пределы.
    var limits = Limits()

    /// Ключи JSON.
    private enum CodingKeys: String, CodingKey {
        /// Поля с тем же именем.
        case version, servers, features, limits
        /// Поля со snake_case.
        case issuedAt = "issued_at", expiresAt = "expires_at"
    }

    /// Разбор с необязательными `features` и `limits`.
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        version = try c.decode(Int.self, forKey: .version)
        issuedAt = try c.decode(Int.self, forKey: .issuedAt)
        expiresAt = try c.decode(Int.self, forKey: .expiresAt)
        servers = try c.decode([Server].self, forKey: .servers)
        features = try c.decodeIfPresent(Features.self, forKey: .features) ?? Features()
        limits = try c.decodeIfPresent(Limits.self, forKey: .limits) ?? Limits()
    }

    /// Адреса по порядку перебора.
    var orderedURLs: [URL] {
        servers.sorted { $0.priority < $1.priority }.compactMap { URL(string: $0.url) }
    }
}

/// Разбор флагов с необязательными полями.
extension ClientConfig.Features {
    /// Ключи совпадают с JSON.
    private enum CodingKeys: String, CodingKey {
        /// Поля с тем же именем.
        case messages, calls, video, callkit, attachments
    }

    /// Разбор: нет поля — выключено.
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        messages = try c.decodeIfPresent(Bool.self, forKey: .messages) ?? false
        calls = try c.decodeIfPresent(Bool.self, forKey: .calls) ?? false
        video = try c.decodeIfPresent(Bool.self, forKey: .video) ?? false
        callkit = try c.decodeIfPresent(Bool.self, forKey: .callkit) ?? false
        attachments = try c.decodeIfPresent(Bool.self, forKey: .attachments) ?? false
    }
}

/// Разбор пределов с необязательными полями.
extension ClientConfig.Limits {
    /// Ключи JSON.
    private enum CodingKeys: String, CodingKey {
        /// Поля со snake_case.
        case messageMaxChars = "message_max_chars", attachmentMaxBytes = "attachment_max_bytes", callMaxMinutes = "call_max_minutes"
    }

    /// Разбор: нет поля — значение по умолчанию.
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        messageMaxChars = try c.decodeIfPresent(Int.self, forKey: .messageMaxChars) ?? BackendFeatures.fallbackMessageMaxChars
        attachmentMaxBytes = try c.decodeIfPresent(Int.self, forKey: .attachmentMaxBytes) ?? BackendFeatures.fallbackAttachmentMaxBytes
        callMaxMinutes = try c.decodeIfPresent(Int.self, forKey: .callMaxMinutes) ?? 240
    }
}

#endif
