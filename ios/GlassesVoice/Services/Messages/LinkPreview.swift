//
//  LinkPreview.swift
//  Inly · Сообщения
//
//  Что делает: хранит превью ссылки сообщения — адрес, заголовок, описание, сайт и признак «картинка превью — вложение
//  этого сообщения»; находит в тексте первую ссылку `https://`.
//  Зачем: превью строит отправитель и кладёт в шифрованное содержимое (`lp`, protocol/e2e.md § «Превью ссылок»,
//  ADR-073): сервер ссылку не видит, получатель по ссылке ничего не загружает.
//  Связи: ChatMessage.linkPreview, E2eContent.linkPreview, LinkPreviewDrafts; аналог Android — LinkPreview.kt.
//

import Foundation

/// Превью ссылки (поля протокола `u`, `t`, `d`, `s`, `img`).
struct LinkPreview: Codable, Equatable, Hashable {
    /// Ссылка ровно как в тексте.
    var url: String
    /// Заголовок.
    var title: String?
    /// Описание.
    var description: String?
    /// Сайт.
    var site: String?
    /// Картинка превью — вложение этого сообщения.
    var image = false

    /// Имена полей протокола.
    enum CodingKeys: String, CodingKey {
        /// Ссылка.
        case url = "u"
        /// Заголовок.
        case title = "t"
        /// Описание.
        case description = "d"
        /// Сайт.
        case site = "s"
        /// Картинка.
        case image = "img"
    }

    /// Длина ссылки.
    static let urlMax = 2048
    /// Длина заголовка.
    static let titleMax = 200
    /// Длина описания.
    static let descriptionMax = 300
    /// Длина названия сайта.
    static let siteMax = 60

    init(url: String, title: String? = nil, description: String? = nil, site: String? = nil, image: Bool = false) {
        self.url = url
        self.title = title
        self.description = description
        self.site = site
        self.image = image
    }

    /// Разбор: поля урезаются до пределов, нет `img` — без картинки.
    init(from decoder: Decoder) throws {
        let box = try decoder.container(keyedBy: CodingKeys.self)
        url = try box.decode(String.self, forKey: .url)
        title = try box.decodeIfPresent(String.self, forKey: .title).map { String($0.prefix(Self.titleMax)) }
        description = try box.decodeIfPresent(String.self, forKey: .description).map { String($0.prefix(Self.descriptionMax)) }
        site = try box.decodeIfPresent(String.self, forKey: .site).map { String($0.prefix(Self.siteMax)) }
        image = (try? box.decodeIfPresent(Bool.self, forKey: .image)) ?? false
    }

    /// Запись: `img` — только `true`, пустые поля не пишутся.
    func encode(to encoder: Encoder) throws {
        var box = encoder.container(keyedBy: CodingKeys.self)
        try box.encode(url, forKey: .url)
        try box.encodeIfPresent(title, forKey: .title)
        try box.encodeIfPresent(description, forKey: .description)
        try box.encodeIfPresent(site, forKey: .site)
        if image { try box.encode(true, forKey: .image) }
    }

    /// Годно для `text`: ссылка есть в тексте, есть заголовок или описание.
    func fits(_ text: String?) -> Bool {
        guard let text, !text.isEmpty, !url.isEmpty else { return false }
        return text.contains(url) && (title != nil || description != nil)
    }

    /// Принятое превью: годное для `text`; «картинка» — только если вложение и правда есть (ADR-073).
    func received(text: String?, hasAttachment: Bool) -> LinkPreview? {
        guard fits(text) else { return nil }
        var preview = self
        if preview.image && !hasAttachment { preview.image = false }
        return preview
    }

    /// Знаки, которыми ссылка в тексте не заканчивается (конец предложения, кавычки).
    private static let trailing: Set<Character> = [".", ",", ";", ":", "!", "?", "'", "\"", "»", "“", "”", "’", ")", "]", "}", ">"]

    /// Первая ссылка `https://` в `text` ровно как в тексте (правила — как `LinkPreview.firstLink` на Android,
    /// векторы `protocol/vectors/link-preview/cases.json`).
    static func firstLink(_ text: String?) -> String? {
        guard let text, !text.isEmpty else { return nil }
        let chars = Array(text)
        let scheme = Array("https://")
        var index = 0
        while index + scheme.count <= chars.count {
            let head = String(chars[index..<index + scheme.count]).lowercased()
            let boundary = index == 0 || !(chars[index - 1].isLetter || chars[index - 1].isNumber)
            if head == "https://" && boundary {
                var end = index
                while end < chars.count && !chars[end].isWhitespace { end += 1 }
                var link = Array(chars[index..<end])
                while let last = link.last, trailing.contains(last) {
                    let balanced = last == ")" && link.filter { $0 == "(" }.count >= link.filter { $0 == ")" }.count
                    if balanced { break }
                    link.removeLast()
                }
                let candidate = String(link)
                let rest = candidate.dropFirst(scheme.count)
                let host = rest.split(whereSeparator: { "/?#".contains($0) }).first.map(String.init) ?? ""
                if !rest.isEmpty && !"/?#".contains(rest.first!) && host.contains(".") && candidate.utf16.count <= urlMax {
                    return candidate
                }
                index += scheme.count
            } else {
                index += 1
            }
        }
        return nil
    }
}
