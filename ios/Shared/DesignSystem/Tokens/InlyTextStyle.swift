//
//  InlyTextStyle.swift
//  Inly · Кит «Sova» · Токены
//
//  Что делает: именованные стили текста — системные text styles с весом/дизайном как сейчас и крупные фиксированные
//  кегли, которые растут с Dynamic Type (`@ScaledMetric` в `InlyFontModifier`).
//  Зачем: экраны пишут `.inlyFont(.headline)` вместо `.font(.system(size:…))` (ADR-0009), Dynamic Type работает везде.
//  Связи: применяется через `.inlyFont(_:)` (InlyFontModifier.swift); используют все компоненты кита.
//

import SwiftUI

/// Стиль текста кита. Для системных стилей `baseSize == nil`; для крупных — базовый кегль и стиль, к которому он
/// масштабируется (при стандартном размере текста кегль равен текущему в коде).
enum InlyTextStyle: CaseIterable {
    /// 42 rounded bold — заголовок «Разговор» (растёт как `.largeTitle`).
    case heroDisplay
    /// 34 rounded semibold — сумма баланса (растёт как `.largeTitle`).
    case amountDisplay
    /// 28 rounded bold — заголовок страницы онбординга (растёт как `.title`).
    case pageTitle
    /// 34 regular — символ фазы разговора (растёт как `.largeTitle`).
    case phaseSymbol
    /// `.title2` bold — заголовок экрана «Перевод» и текущая строка перевода.
    case screenTitle
    /// `.title2` semibold — заголовок листа согласия.
    case sheetTitle
    /// `.headline` — заголовки карточек, главная кнопка, название пакета.
    case headline
    /// `.body` — обычный текст.
    case body
    /// `.body` semibold — подпись кнопок (согласие, онбординг, покупка) и прежние строки перевода.
    case bodyEmphasized
    /// `.callout` — пункты согласия, причина paywall, текст для собеседника.
    case callout
    /// `.subheadline` — статус, строки «ключ — значение», тихие кнопки.
    case subheadline
    /// `.subheadline` semibold — название языка на плашке, статус переводчика.
    case subheadlineEmphasized
    /// `.footnote` — подвал согласия, статус настройки, баннер.
    case footnote
    /// `.caption` — подсказки и юридические ссылки.
    case caption
    /// `.caption` bold — надзаголовки секций.
    case captionBold
    /// `.caption` bold с трекингом 2 — словесный знак «SOVA».
    case wordmark
    /// `.caption2` — мета-строки и реплики на часах.
    case caption2
    /// `.caption2` semibold — чип и подпись говорящего.
    case caption2Semibold
    /// `.caption2` bold — бейдж «LIVE» и роль в реплике.
    case caption2Bold

    /// Базовый кегль фиксированного стиля (`nil` — системный text style без фиксированного размера).
    var baseSize: CGFloat? {
        switch self {
        case .heroDisplay: return 42
        case .amountDisplay: return 34
        case .pageTitle: return 28
        case .phaseSymbol: return InlySize.phaseSymbol
        #if os(iOS)
        // На телефоне мелкие стили на единицу крупнее системных: подсказки и время читались с трудом (C-0126).
        case .footnote: return 14
        case .caption, .captionBold, .wordmark: return 13
        case .caption2, .caption2Semibold, .caption2Bold: return 12
        #endif
        default: return nil
        }
    }

    /// Системный стиль: сам шрифт для системных стилей и ориентир масштабирования для фиксированных.
    var textStyle: Font.TextStyle {
        switch self {
        case .heroDisplay, .amountDisplay, .phaseSymbol: return .largeTitle
        case .pageTitle: return .title
        case .screenTitle, .sheetTitle: return .title2
        case .headline: return .headline
        case .body, .bodyEmphasized: return .body
        case .callout: return .callout
        case .subheadline, .subheadlineEmphasized: return .subheadline
        case .footnote: return .footnote
        case .caption, .captionBold, .wordmark: return .caption
        case .caption2, .caption2Semibold, .caption2Bold: return .caption2
        }
    }

    /// Насыщенность (`nil` — как у системного стиля).
    var weight: Font.Weight? {
        switch self {
        case .heroDisplay, .pageTitle, .screenTitle, .captionBold, .wordmark, .caption2Bold: return .bold
        case .amountDisplay, .sheetTitle, .bodyEmphasized, .subheadlineEmphasized, .caption2Semibold: return .semibold
        case .phaseSymbol, .headline, .body, .callout, .subheadline, .footnote, .caption, .caption2: return nil
        }
    }

    /// Дизайн гарнитуры: rounded у крупных заголовков и суммы.
    var design: Font.Design? {
        switch self {
        case .heroDisplay, .amountDisplay, .pageTitle: return .rounded
        default: return nil
        }
    }

    /// Межбуквенный трекинг (0 — без изменений).
    var tracking: CGFloat {
        self == .wordmark ? 2 : 0
    }

    /// Шрифт стиля; `scaledSize` — кегль после Dynamic Type (используется только у фиксированных стилей).
    func font(scaledSize: CGFloat) -> Font {
        if baseSize != nil {
            return .system(size: scaledSize, weight: weight ?? .regular, design: design ?? .default)
        }
        let base = Self.systemFont(textStyle)
        if let weight { return base.weight(weight) }
        return base
    }

    /// Системный шрифт стиля — те же статические `Font.headline`, `Font.caption`…, что сейчас пишут экраны.
    private static func systemFont(_ style: Font.TextStyle) -> Font {
        switch style {
        case .largeTitle: return .largeTitle
        case .title: return .title
        case .title2: return .title2
        case .title3: return .title3
        case .headline: return .headline
        case .subheadline: return .subheadline
        case .callout: return .callout
        case .footnote: return .footnote
        case .caption: return .caption
        case .caption2: return .caption2
        default: return .body
        }
    }
}
