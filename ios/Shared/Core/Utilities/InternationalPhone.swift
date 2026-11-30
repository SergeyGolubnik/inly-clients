//
//  InternationalPhone.swift
//  Inly · Общее: утилиты
//
//  Что делает: переводит номер из адресной книги в международный вид из одних цифр («8 916 123-45-67» при регионе RU →
//  «79161234567») для ссылок мессенджеров, которым нужен номер с кодом страны (`wa.me/<номер>`, `tg://resolve?phone=`).
//  Зачем: ERR-0158 (26.09): Telegram и WhatsApp открывают чат человека только по номеру с кодом страны, а в контактах
//  номера часто местные. Правила — для стран, где вероятны пользователи (СНГ, Европа, США); неизвестный местный
//  формат → nil, и мессенджер открывает выбор чата (текст — в буфере), а не чужой номер.
//  Связи: MessengerApp (`draftURL`, `fillsRecipient`); InternationalPhoneTests.
//

import Foundation

/// Номер телефона в международном виде.
enum InternationalPhone {
    /// Правило страны для местных номеров.
    struct Rule: Equatable {
        /// Код страны без «+».
        let code: String
        /// Национальный префикс, который убирается перед кодом («0», «8», «80»; nil — нет).
        let trunk: String?
        /// Допустимая длина номера без кода страны и национального префикса.
        let lengths: ClosedRange<Int>
    }

    /// Допустимая длина международного номера (E.164 — до 15 цифр).
    static let internationalLengths = 8...15

    /// Правила по региону устройства (ISO 3166-1 alpha-2).
    static let rules: [String: Rule] = [
        "RU": Rule(code: "7", trunk: "8", lengths: 10...10),
        "KZ": Rule(code: "7", trunk: "8", lengths: 10...10),
        "BY": Rule(code: "375", trunk: "80", lengths: 9...9),
        "UA": Rule(code: "380", trunk: "0", lengths: 9...9),
        "MD": Rule(code: "373", trunk: "0", lengths: 8...8),
        "GE": Rule(code: "995", trunk: "0", lengths: 9...9),
        "AM": Rule(code: "374", trunk: "0", lengths: 8...8),
        "AZ": Rule(code: "994", trunk: "0", lengths: 9...9),
        "KG": Rule(code: "996", trunk: "0", lengths: 9...9),
        "UZ": Rule(code: "998", trunk: nil, lengths: 9...9),
        "US": Rule(code: "1", trunk: nil, lengths: 10...10),
        "CA": Rule(code: "1", trunk: nil, lengths: 10...10),
        "GB": Rule(code: "44", trunk: "0", lengths: 9...10),
        "IE": Rule(code: "353", trunk: "0", lengths: 7...9),
        "DE": Rule(code: "49", trunk: "0", lengths: 6...11),
        "AT": Rule(code: "43", trunk: "0", lengths: 6...12),
        "CH": Rule(code: "41", trunk: "0", lengths: 9...9),
        "FR": Rule(code: "33", trunk: "0", lengths: 9...9),
        "BE": Rule(code: "32", trunk: "0", lengths: 8...9),
        "NL": Rule(code: "31", trunk: "0", lengths: 9...9),
        "ES": Rule(code: "34", trunk: nil, lengths: 9...9),
        "PT": Rule(code: "351", trunk: nil, lengths: 9...9),
        "IT": Rule(code: "39", trunk: nil, lengths: 6...11),
        "PL": Rule(code: "48", trunk: nil, lengths: 9...9),
        "CZ": Rule(code: "420", trunk: nil, lengths: 9...9),
        "SI": Rule(code: "386", trunk: "0", lengths: 8...8),
        "HR": Rule(code: "385", trunk: "0", lengths: 8...9),
        "RS": Rule(code: "381", trunk: "0", lengths: 8...9),
        "ME": Rule(code: "382", trunk: "0", lengths: 8...8),
        "GR": Rule(code: "30", trunk: nil, lengths: 10...10),
        "CY": Rule(code: "357", trunk: nil, lengths: 8...8),
        "TR": Rule(code: "90", trunk: "0", lengths: 10...10),
        "IL": Rule(code: "972", trunk: "0", lengths: 8...9),
        "AE": Rule(code: "971", trunk: "0", lengths: 8...9),
        "LV": Rule(code: "371", trunk: nil, lengths: 8...8),
        "LT": Rule(code: "370", trunk: "8", lengths: 8...8),
        "EE": Rule(code: "372", trunk: nil, lengths: 7...8),
        "FI": Rule(code: "358", trunk: "0", lengths: 5...11),
        "SE": Rule(code: "46", trunk: "0", lengths: 7...9),
        "NO": Rule(code: "47", trunk: nil, lengths: 8...8),
        "DK": Rule(code: "45", trunk: nil, lengths: 8...8),
        "TH": Rule(code: "66", trunk: "0", lengths: 8...9),
    ]

    /// Международный номер из цифр без «+» (nil — номера нет или местный формат этой страны неизвестен).
    /// `region` — регион устройства: по нему дописывается код страны к местному номеру.
    static func digits(_ raw: String?, region: String?) -> String? {
        guard let raw else { return nil }
        // Номер без пробелов по краям.
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        // Только цифры ASCII (скобки, дефисы и пробелы — долой).
        let digits = String(trimmed.filter { $0.isASCII && $0.isNumber })
        guard !digits.isEmpty else { return nil }
        if trimmed.hasPrefix("+") { return international(digits) }
        if digits.hasPrefix("00") { return international(String(digits.dropFirst(2))) }
        guard let region = region?.uppercased(), let rule = rules[region] else { return nil }
        // Выход на международную линию «8-10» (Россия, Казахстан, Беларусь).
        if rule.trunk?.hasPrefix("8") == true, digits.hasPrefix("810") { return international(String(digits.dropFirst(3))) }
        // Уже с кодом страны, только без «+»: длиннее любого местного номера.
        if digits.hasPrefix(rule.code), digits.count > rule.lengths.upperBound,
           rule.lengths.contains(digits.count - rule.code.count) {
            return international(digits)
        }
        // Местный номер с национальным префиксом.
        if let trunk = rule.trunk, digits.hasPrefix(trunk), rule.lengths.contains(digits.count - trunk.count) {
            return international(rule.code + digits.dropFirst(trunk.count))
        }
        // Местный номер без префикса.
        if rule.lengths.contains(digits.count) { return international(rule.code + digits) }
        return nil
    }

    /// Номер допустимой длины или nil.
    private static func international(_ digits: String) -> String? {
        internationalLengths.contains(digits.count) ? digits : nil
    }
}
