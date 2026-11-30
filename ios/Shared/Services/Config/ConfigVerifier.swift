//
//  ConfigVerifier.swift
//  Inly · Конфиг сервера
//
//  Что делает: проверяет ответ `GET /v1/config`: подпись ECDSA P-256 / SHA-256 байтов payload зашитым ключом по
//  `key_id`, срок годности, непустой список https-адресов; отдаёт `ClientConfig` или `nil`.
//  Зачем: неподписанный, подделанный или просроченный конфиг игнорируется (C-0010) — адреса не подменить.
//  Связи: ConfigKeys, ClientConfig, ServerDirectory; сервер — `server/lib/client-config.mjs`; Android — ConfigVerifier.kt.
//

#if !os(watchOS)
import CryptoKit
import Foundation

/// Проверка ответа `GET /v1/config`.
struct ConfigVerifier {
    /// Открытые ключи по `key_id` (base64 DER SPKI).
    var keys: [String: String] = ConfigKeys.pinned

    /// Конфиг из тела ответа или `nil`, если он не принят (подпись, ключ, срок, адреса).
    func verify(_ body: Data, now: Date = Date()) -> ClientConfig? {
        guard let envelope = (try? JSONSerialization.jsonObject(with: body)) as? [String: Any],
              let payloadText = envelope["payload"] as? String,
              let signatureText = envelope["signature"] as? String,
              let keyID = envelope["key_id"] as? String,
              let keyText = keys[keyID], let keyData = Data(base64Encoded: keyText),
              let key = try? P256.Signing.PublicKey(derRepresentation: keyData),
              let payload = Self.base64URL(payloadText), let signatureData = Self.base64URL(signatureText),
              let signature = try? P256.Signing.ECDSASignature(derRepresentation: signatureData),
              key.isValidSignature(signature, for: payload),
              let config = try? JSONDecoder().decode(ClientConfig.self, from: payload) else { return nil }
        let usable = config.expiresAt > Int(now.timeIntervalSince1970) && !config.servers.isEmpty
            && config.servers.allSatisfy { $0.url.hasPrefix("https://") }
        return usable ? config : nil
    }

    /// base64url без `=` → байты.
    static func base64URL(_ text: String) -> Data? {
        var base64 = text.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        while base64.count % 4 != 0 { base64 += "=" }
        return Data(base64Encoded: base64)
    }
}
#endif
