//
//  LinkPreviewHtml.swift
//  Inly · Превью ссылок
//
//  Что делает: достаёт из заголовка HTML-страницы заголовок, описание, сайт и адрес картинки для превью ссылки
//  (`og:`, `twitter:`, `<title>`, `meta description`), раскрывает HTML-сущности, схлопывает пробелы, режет по пределам.
//  Зачем: превью строит отправитель (ADR-073, protocol/e2e.md § «Превью ссылок»); правила общие с Android —
//  векторы `protocol/vectors/link-preview/cases.json`.
//  Связи: зовёт LinkPreviewLoader; аналог Android — LinkPreviewHtml.kt.
//

import Foundation

/// Поля превью со страницы.
struct LinkPreviewPage: Equatable {
    /// Заголовок.
    var title: String?
    /// Описание.
    var description: String?
    /// Название сайта (или хост без `www.`).
    var site: String?
    /// Абсолютный адрес картинки `https://`.
    var imageURL: String?
}

/// Разбор заголовка HTML-страницы.
enum LinkPreviewHtml {
    private static let meta = try! NSRegularExpression(pattern: "<meta\\b[^>]*>", options: [.caseInsensitive])
    private static let attribute = try! NSRegularExpression(
        pattern: "([a-zA-Z_:-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))")
    private static let titleTag = try! NSRegularExpression(pattern: "<title\\b[^>]*>(.*?)</title>",
                                                          options: [.caseInsensitive, .dotMatchesLineSeparators])
    private static let headEnd = try! NSRegularExpression(pattern: "</head\\s*>", options: [.caseInsensitive])
    private static let entity = try! NSRegularExpression(pattern: "&(#[0-9]+|#[xX][0-9a-fA-F]+|[a-zA-Z]+);")
    private static let spaces = try! NSRegularExpression(pattern: "\\s+")
    private static let named: [String: String] = [
        "amp": "&", "lt": "<", "gt": ">", "quot": "\"", "apos": "'", "nbsp": " ",
        "laquo": "«", "raquo": "»", "mdash": "—", "ndash": "–", "hellip": "…",
    ]

    /// Поля превью страницы `html`, загруженной по адресу `base` (после перенаправлений).
    static func parse(_ html: String, base: String) -> LinkPreviewPage {
        let full = html as NSString
        let headRange = headEnd.firstMatch(in: html, range: NSRange(location: 0, length: full.length))
        let head = headRange.map { full.substring(to: $0.range.location) } ?? html
        let tags = metaTags(head)
        let ns = head as NSString
        let pageTitle = titleTag.firstMatch(in: head, range: NSRange(location: 0, length: ns.length))
            .map { ns.substring(with: $0.range(at: 1)) }
        let title = clean(tags["og:title"] ?? tags["twitter:title"] ?? pageTitle, max: LinkPreview.titleMax)
        let description = clean(tags["og:description"] ?? tags["twitter:description"] ?? tags["description"],
                                max: LinkPreview.descriptionMax)
        let site = clean(tags["og:site_name"], max: LinkPreview.siteMax) ?? host(base)
        let image = (tags["og:image"] ?? tags["twitter:image"] ?? tags["twitter:image:src"])
            .flatMap { resolve(base: base, link: decode($0).trimmingCharacters(in: .whitespacesAndNewlines)) }
        return LinkPreviewPage(title: title, description: description, site: site, imageURL: image)
    }

    /// Мета-теги: `property` или `name` (в нижнем регистре) → `content`; первый выигрывает.
    private static func metaTags(_ head: String) -> [String: String] {
        let ns = head as NSString
        var out: [String: String] = [:]
        for tag in meta.matches(in: head, range: NSRange(location: 0, length: ns.length)) {
            let text = ns.substring(with: tag.range)
            let tagNS = text as NSString
            var attributes: [String: String] = [:]
            for match in attribute.matches(in: text, range: NSRange(location: 0, length: tagNS.length)) {
                let name = tagNS.substring(with: match.range(at: 1)).lowercased()
                let value = (2...4).compactMap { index -> String? in
                    let range = match.range(at: index)
                    return range.location == NSNotFound ? nil : tagNS.substring(with: range)
                }.first { !$0.isEmpty } ?? ""
                attributes[name] = value
            }
            guard let key = (attributes["property"] ?? attributes["name"])?.lowercased(),
                  let content = attributes["content"], out[key] == nil else { continue }
            out[key] = content
        }
        return out
    }

    /// Текст поля: сущности раскрыты, пробелы схлопнуты, не длиннее `max` знаков UTF-16 (обрезанное кончается «…»).
    static func clean(_ raw: String?, max: Int) -> String? {
        guard let raw else { return nil }
        let decoded = decode(raw) as NSString
        let text = spaces.stringByReplacingMatches(in: decoded as String, range: NSRange(location: 0, length: decoded.length),
                                                   withTemplate: " ").trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return nil }
        let units = Array(text.utf16)
        guard units.count > max else { return text }
        var cut = max - 1
        if cut > 0, UTF16.isTrailSurrogate(units[cut]) { cut -= 1 } // не резать символ пополам
        let head = String(decoding: units[0..<cut], as: UTF16.self)
        return head.replacingOccurrences(of: "\\s+$", with: "", options: .regularExpression) + "…"
    }

    /// HTML-сущности: числовые и частые именованные; неизвестные остаются как есть.
    private static func decode(_ text: String) -> String {
        let ns = text as NSString
        var out = ""
        var last = 0
        for match in entity.matches(in: text, range: NSRange(location: 0, length: ns.length)) {
            out += ns.substring(with: NSRange(location: last, length: match.range.location - last))
            let whole = ns.substring(with: match.range)
            let name = ns.substring(with: match.range(at: 1))
            out += replacement(name) ?? whole
            last = match.range.location + match.range.length
        }
        out += ns.substring(from: last)
        return out
    }

    private static func replacement(_ name: String) -> String? {
        if name.hasPrefix("#x") || name.hasPrefix("#X") { return scalar(UInt32(name.dropFirst(2), radix: 16)) }
        if name.hasPrefix("#") { return scalar(UInt32(name.dropFirst())) }
        return named[name.lowercased()]
    }

    private static func scalar(_ value: UInt32?) -> String? {
        guard let value, value > 0, let scalar = Unicode.Scalar(value) else { return nil }
        return String(Character(scalar))
    }

    /// Хост без `www.`.
    private static func host(_ url: String) -> String? {
        guard let host = URL(string: url)?.host?.lowercased(), !host.isEmpty else { return nil }
        return host.hasPrefix("www.") ? String(host.dropFirst(4)) : host
    }

    /// Абсолютный адрес картинки относительно `base`; только `https`.
    private static func resolve(base: String, link: String) -> String? {
        guard !link.isEmpty, let baseURL = URL(string: base),
              let url = URL(string: link.replacingOccurrences(of: " ", with: "%20"), relativeTo: baseURL)?.absoluteURL,
              url.scheme?.lowercased() == "https", url.host != nil else { return nil }
        return url.absoluteString
    }
}
