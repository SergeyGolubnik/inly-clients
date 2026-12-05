//
//  LinkPreviewLoader.swift
//  Inly · Превью ссылок
//
//  Что делает: открывает ссылку прямо с устройства отправителя (не через сервер Inly) с ограничениями протокола —
//  только https, без локальных адресов, ≤3 перенаправлений, 5 с на всё, HTML ≤1 МБ, картинка ≤2 МБ, без cookie и кэша —
//  и отдаёт поля превью и байты картинки.
//  Зачем: ADR-073 — превью строит отправитель, сервер ссылку не видит, получатель по ссылке ничего не грузит.
//  Связи: разбирает LinkPreviewHtml; зовёт LinkPreviewDrafts; аналог Android — LinkPreviewLoader.kt.
//

import Foundation

/// Загруженное превью: поля (картинку в `image` кладёт отправка) и байты картинки как отдал сайт.
struct LoadedLinkPreview {
    /// Поля превью.
    var preview: LinkPreview
    /// Байты картинки; nil — без картинки.
    var image: Data?
}

/// Загрузка превью ссылки.
protocol LinkPreviewLoading: Sendable {
    /// Превью ссылки `url` (как в тексте); не вышло или нечего показать — nil.
    func load(_ url: String) async -> LoadedLinkPreview?
}

/// Загрузка через свой эфемерный URLSession.
final class HTTPLinkPreviewLoader: LinkPreviewLoading, @unchecked Sendable {
    /// Время на всё, секунд.
    static let totalSeconds: TimeInterval = 5
    /// Перенаправлений не больше.
    static let maxRedirects = 3
    /// Предел HTML, байт.
    static let htmlMaxBytes = 1024 * 1024
    /// Предел картинки, байт.
    static let imageMaxBytes = 2 * 1024 * 1024
    /// Общий User-Agent (protocol/e2e.md).
    static let userAgent = "Mozilla/5.0 (compatible; InlyLinkPreview/1)"

    private let session: URLSession

    init() {
        let config = URLSessionConfiguration.ephemeral
        config.httpCookieStorage = nil
        config.httpShouldSetCookies = false
        config.urlCache = nil
        config.requestCachePolicy = .reloadIgnoringLocalAndRemoteCacheData
        config.timeoutIntervalForRequest = Self.totalSeconds
        config.timeoutIntervalForResource = Self.totalSeconds
        session = URLSession(configuration: config)
    }

    func load(_ url: String) async -> LoadedLinkPreview? {
        await withTaskGroup(of: LoadedLinkPreview?.self) { group in
            group.addTask { await self.fetch(url) }
            group.addTask {
                try? await Task.sleep(nanoseconds: UInt64(Self.totalSeconds * 1_000_000_000))
                return nil
            }
            let first = await group.next() ?? nil
            group.cancelAll()
            return first
        }
    }

    private func fetch(_ link: String) async -> LoadedLinkPreview? {
        guard let start = await Self.allowedResolved(link),
              let (finalURL, html) = await page(start) else { return nil }
        let page = LinkPreviewHtml.parse(html, base: finalURL.absoluteString)
        guard page.title != nil || page.description != nil else { return nil }
        let preview = LinkPreview(url: link, title: page.title, description: page.description, site: page.site)
        var image: Data?
        if let imageLink = page.imageURL, let imageURL = await Self.allowedResolved(imageLink) {
            image = await self.image(imageURL)
        }
        return LoadedLinkPreview(preview: preview, image: image)
    }

    /// Страница: перенаправления по одному (каждое — снова проверка адреса), HTML до `</head>` и не больше предела.
    private func page(_ start: URL) async -> (URL, String)? {
        let guardian = RedirectGuard()
        var request = Self.request(start, accept: "text/html,application/xhtml+xml")
        request.httpMethod = "GET"
        guard let (bytes, response) = try? await session.bytes(for: request, delegate: guardian),
              let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode) else { return nil }
        let type = http.mimeType?.lowercased()
        guard type == nil || type == "text/html" || type == "application/xhtml+xml" else { return nil }
        let data = await Self.read(bytes, limit: Self.htmlMaxBytes, stopAtHead: true)
        let encoding = http.textEncodingName
            .map { CFStringConvertEncodingToNSStringEncoding(CFStringConvertIANACharSetNameToEncoding($0 as CFString)) }
            .map { String.Encoding(rawValue: $0) }
        let text = encoding.flatMap { String(data: data, encoding: $0) }
            ?? String(data: data, encoding: .utf8) ?? String(decoding: data, as: UTF8.self)
        return (http.url ?? start, text)
    }

    /// Картинка: ответ с типом image, не больше предела; по перенаправлениям не идём.
    private func image(_ url: URL) async -> Data? {
        let guardian = RedirectGuard(maxRedirects: 0)
        guard let (bytes, response) = try? await session.bytes(for: Self.request(url, accept: "image/*"), delegate: guardian),
              let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode),
              http.mimeType?.lowercased().hasPrefix("image/") == true,
              http.expectedContentLength <= Int64(Self.imageMaxBytes) else { return nil }
        let data = await Self.read(bytes, limit: Self.imageMaxBytes, stopAtHead: false)
        return data.isEmpty || data.count >= Self.imageMaxBytes ? nil : data
    }

    private static func request(_ url: URL, accept: String) -> URLRequest {
        var request = URLRequest(url: url)
        request.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        request.setValue(accept, forHTTPHeaderField: "Accept")
        request.setValue(Locale.current.language.languageCode?.identifier ?? "en", forHTTPHeaderField: "Accept-Language")
        return request
    }

    /// Тело не длиннее `limit`; HTML — до `</head`.
    private static func read(_ bytes: URLSession.AsyncBytes, limit: Int, stopAtHead: Bool) async -> Data {
        var data = Data()
        let marker = Array("</head".utf8)
        var matched = 0
        do {
            for try await byte in bytes {
                data.append(byte)
                if data.count >= limit { break }
                if stopAtHead {
                    let lower = (byte >= 65 && byte <= 90) ? byte + 32 : byte
                    matched = lower == marker[matched] ? matched + 1 : (lower == marker[0] ? 1 : 0)
                    if matched == marker.count { break }
                }
            }
        } catch {
            return data
        }
        return data
    }

    /// Адрес годен (`allowed`) и его имя разрешается только в публичные адреса.
    static func allowedResolved(_ link: String) async -> URL? {
        guard let url = allowed(link), let host = url.host else { return nil }
        let addresses = await Task.detached { PublicAddress.resolve(host) }.value
        guard !addresses.isEmpty, !addresses.contains(where: PublicAddress.isPrivate) else { return nil }
        return url
    }

    /// Адрес годен для загрузки: https, хост — имя (не IP-литерал), не локальное имя.
    static func allowed(_ link: String) -> URL? {
        guard let url = URL(string: link), url.scheme?.lowercased() == "https",
              let host = url.host?.lowercased(), !host.isEmpty else { return nil }
        let literal = host.contains(":") || host.allSatisfy { $0.isNumber || $0 == "." }
        let local = host == "localhost" || host.hasSuffix(".localhost") || host.hasSuffix(".local") ||
            host.hasSuffix(".internal") || !host.contains(".")
        return literal || local ? nil : url
    }
}

/// Перенаправления одной загрузки: не больше предела, каждое — снова проверка адреса.
private final class RedirectGuard: NSObject, URLSessionTaskDelegate, @unchecked Sendable {
    private let maxRedirects: Int
    private var count = 0

    init(maxRedirects: Int = HTTPLinkPreviewLoader.maxRedirects) {
        self.maxRedirects = maxRedirects
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest) async -> URLRequest? {
        count += 1
        guard count <= maxRedirects, let link = request.url?.absoluteString,
              await HTTPLinkPreviewLoader.allowedResolved(link) != nil else { return nil }
        return request
    }
}

/// Публичные и частные адреса.
enum PublicAddress {
    /// Адреса имени `host` строками (IPv4/IPv6); не разрешилось — пусто.
    static func resolve(_ host: String) -> [String] {
        var hints = addrinfo(ai_flags: 0, ai_family: AF_UNSPEC, ai_socktype: SOCK_STREAM, ai_protocol: 0,
                             ai_addrlen: 0, ai_canonname: nil, ai_addr: nil, ai_next: nil)
        var result: UnsafeMutablePointer<addrinfo>?
        guard getaddrinfo(host, nil, &hints, &result) == 0, let first = result else { return [] }
        defer { freeaddrinfo(first) }
        var out: [String] = []
        var cursor: UnsafeMutablePointer<addrinfo>? = first
        while let info = cursor {
            var buffer = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            if getnameinfo(info.pointee.ai_addr, info.pointee.ai_addrlen, &buffer, socklen_t(buffer.count), nil, 0,
                           NI_NUMERICHOST) == 0 {
                out.append(String(cString: buffer))
            }
            cursor = info.pointee.ai_next
        }
        return out
    }

    /// Частный, петлевой, локальный, групповой или CGNAT (100.64/10), уникальный локальный IPv6 (fc00::/7).
    static func isPrivate(_ address: String) -> Bool {
        if address.contains(":") {
            let lower = address.lowercased().split(separator: "%").first.map(String.init) ?? address
            if lower == "::1" || lower == "::" { return true }
            if lower.hasPrefix("::ffff:") { return isPrivate(String(lower.dropFirst(7))) }
            let first = lower.split(separator: ":").first.flatMap { UInt16($0, radix: 16) } ?? 0
            return (first & 0xFE00) == 0xFC00 || (first & 0xFFC0) == 0xFE80 || (first & 0xFF00) == 0xFF00
        }
        let parts = address.split(separator: ".").compactMap { Int($0) }
        guard parts.count == 4 else { return true }
        let (a, b) = (parts[0], parts[1])
        return a == 0 || a == 10 || a == 127 || (a == 169 && b == 254) || (a == 172 && (16...31).contains(b)) ||
            (a == 192 && b == 168) || (a == 100 && (64...127).contains(b)) || a >= 224
    }
}
