//
//  InlyLegalLink.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Содержимое
//
//  Что делает: одна юридическая ссылка — подпись и адрес.
//  Зачем: данные для `InlyLegalLinks` (порядок и адреса задаёт вызывающий: политика, условия).
//  Связи: `InlyLegalLinks`; согласие, paywall (фаза 4).
//

import Foundation

/// Юридическая ссылка.
struct InlyLegalLink: Identifiable, Hashable {
    /// Подпись (уже локализована).
    let title: String
    /// Адрес документа.
    let url: URL
    /// Идентификатор для `ForEach` — адрес.
    var id: URL { url }
}

#if DEBUG
/// Удобные варианты юридической ссылки.
extension InlyLegalLink {
    /// Демо-ссылки для превью (адреса example.com; превью в сеть не ходят).
    static let previewLinks = [
        InlyLegalLink(title: String("Privacy"), url: URL(string: "https://example.com/privacy")!),
        InlyLegalLink(title: String("Terms"), url: URL(string: "https://example.com/terms")!),
    ]
}
#endif
