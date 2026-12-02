//
//  InlyColor.swift
//  Inly · Кит «Sova» · Токены
//
//  Что делает: даёт все цвета приложения по ролям — фирменные из DesignSystem.xcassets и системные семантические.
//  Зачем: один источник цвета для iPhone и часов; экраны не пишут `Color(red:…)`, `.white` и `.orange` сами (ADR-0009).
//  Связи: ассеты — Shared/Resources/DesignSystem.xcassets/Colors (символы `ColorResource` генерирует Xcode);
//         используют компоненты кита, `Theme` (прослойка до фазы 4) и тесты DesignSystemTests.
//
//  Значения — ТЕКУЩИЕ из кода (палитра D в тёмной теме, 24.09), чтобы экраны после перевода на кит не изменились.
//  Расхождение с Docs/Design.md (bg #141516, signal #B6E86A) решает владелец.
//

import SwiftUI
import UIKit

/// Цвета кита по ролям. Фирменные — из ассетов (sRGB), системные — семантические цвета SwiftUI.
enum InlyColor {
    // MARK: Фирменные (ассеты)

    /// Мятный акцент бренда (#63EBC4 ≈ 0.39/0.92/0.77): tint, главная кнопка, иконки пунктов, полоса баланса.
    static let accent = Color(.brandAccent)
    /// Точка текущей страницы системного индикатора (UIPageControl, онбординг): акцент — белая не видна в светлой теме.
    static var pageDotCurrent: UIColor { UIColor(accent) }
    /// Точки остальных страниц: акцент с прозрачностью.
    static var pageDot: UIColor { UIColor(accent).withAlphaComponent(0.3) }
    #if os(iOS)
    /// Значки списков CarPlay: светлые ночью, тёмные днём (вариант под тему машины, 12.10).
    static let carPlayIcon = UIColor.label
    #endif
    /// Фон экранов (#0A1316 ≈ 0.04/0.075/0.085); тот же цвет — у экрана запуска (`UILaunchScreen`).
    static let screenBackground = Color(.screenBackground)
    /// Чёрный текст на акценте: главная кнопка «Разговора» и «Перевода», плашки языков.
    static let onAccent = Color(.onAccent)
    /// Тёмный текст на акценте цвета фона: кнопки согласия, онбординга, покупки, часов и значки иллюстраций.
    /// Отдельный токен, а не `onAccent`: сейчас в коде два разных цвета (#000 и #0A1316), сводит их владелец.
    static let onAccentDeep = Color(.screenBackground)
    /// Язык пользователя (коралл #F28A70); он же — тон низкого баланса и причины paywall.
    static let languageUser = Color(.languageUser)
    /// Язык собеседника (охра #DFB040); он же — чип «популярный».
    static let languageOther = Color(.languageOther)
    /// Заливка карточки: белый α 0.055 поверх фона.
    static let surfaceCard = Color(.surfaceCard)
    /// Обводка карточки: белый α 0.07.
    static let surfaceCardStroke = Color(.surfaceCardStroke)
    /// Заливка компактной карточки часов (последние реплики): белый α 0.07, без обводки.
    static let surfaceCardCompact = Color(.surfaceCardCompact)
    /// Трек полосы баланса: белый α 0.08.
    static let progressTrack = Color(.progressTrack)
    /// Неактивный столбик индикатора уровня микрофона: белый α 0.15.
    static let levelMeterInactive = Color(.levelMeterInactive)
    /// Текст словесного знака «SOVA» в шапке «Разговора» (белый).
    static let wordmark = Color(.wordmark)
    /// Белая обводка выбранной (принудительной) плашки языка, 2 pt.
    static let selectionStroke = Color(.selectionStroke)
    /// Корпус телефона на иллюстрациях онбординга: белый α 0.92.
    static let illustrationDevice = Color(.illustrationDevice)

    // MARK: Системные (семантические)

    /// Основной текст — системный `.primary` (сейчас приложение только тёмное).
    static let textPrimary = Color.primary
    /// Вторичный текст как `Color` (серый зрачок «выключено», вторичные строки часов) — системный `.secondary`.
    static let textSecondary = Color.secondary
    /// Основной текст как иерархический стиль: `.foregroundStyle(InlyColor.primaryStyle)` — ровно как `.primary`; пара
    /// к `secondaryStyle` для выбора тоном в `?:` (ERR-0114: реплики ассистента на часах шли системным `.primary`).
    static let primaryStyle = HierarchicalShapeStyle.primary
    /// Вторичный текст как иерархический стиль: `.foregroundStyle(InlyColor.secondaryStyle)` — ровно как `.secondary`
    /// в текущем коде (оттенок зависит от контекста, в отличие от `Color.secondary`).
    static let secondaryStyle = HierarchicalShapeStyle.secondary
    /// Предупреждение — системный оранжевый: статус «не настроено», ошибки карточек и подсказки двойного режима.
    static let warning = Color.orange
    /// Ошибка — системный красный (сейчас в экранах не встречается; для деструктивных подтверждений).
    static let error = Color.red
    /// Заливка кнопки цифры на клавиатуре кода (C-0047).
    static let pinKey = Color(.tertiarySystemFill)
    /// Нейтральная кнопка свайпа строки чата («Без звука», «В архив»; Ф9c).
    static let swipeNeutral = Color.gray
    /// Подпись и значок на серой и красной кнопке свайпа.
    static let swipeForeground = Color.white
    /// Фон полноэкранного просмотра фото и видео (Ф9b): чёрный в обеих темах.
    static let mediaBackground = Color.black
    /// Затемнение под значками и подписями поверх фото и видео в пузыре (Ф9b): чёрный 48 %, в обеих темах.
    static let mediaScrim = Color.black.opacity(0.48)
    /// Символы и текст поверх видео звонка (кнопка «Сменить камеру» на своём превью).
    static let onVideo = Color.white
    /// Модули QR-кода: тёмные на светлом в обеих темах — иначе камеры и сканеры его не читают (2.0).
    static let qrModules = Color.black
    /// Поле QR-кода (светлое в обеих темах).
    static let qrBackground = Color.white
}
