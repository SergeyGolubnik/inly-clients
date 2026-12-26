//
//  ReadingTextSize.swift
//  Inly · Модели · Настройки
//
//  Что делает: размер текста режима чтения (C-0126, ADR-116): как в телефоне, крупный, очень крупный.
//  Зачем: людям со слабым зрением не нужно искать настройки телефона; выбор действует поверх системного.
//  Связи: AppSettings (хранит), AppearanceApplier (ставит окнам), «Оформление»; Android — ReadingSettings.kt.
//

/// Размер текста; значения хранятся на устройстве — не менять.
enum ReadingTextSize: String, CaseIterable, Sendable {
    /// Как в телефоне, крупный, очень крупный.
    case system, large, huge

    /// На сколько ступеней Dynamic Type крупнее системного (≈ ×1.3 и ×1.6, как на Android).
    var steps: Int {
        switch self {
        case .system: return 0
        case .large: return 3
        case .huge: return 4
        }
    }
}
