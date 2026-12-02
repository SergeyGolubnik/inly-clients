//
//  InlySize.swift
//  Inly · Кит «Sova» · Токены
//
//  Что делает: фиксированные размеры кита — ширина колонки, размеры знака Inly, иконок, полос и иллюстраций.
//  Зачем: экраны не пишут числа во `.frame(…)` (ADR-0009); значения — текущие из кода (24.09).
//  Связи: `.inlyReadableWidth()`, `InlyMark`, `InlyMeterBar`, `InlyLevelMeter`, `InlyCaptureImage`, онбординг (фаза 4),
//  значки голосового управления CarPlay (CarPlayTemplateFactory).
//

import CoreGraphics

/// Размеры кита.
enum InlySize {
    // MARK: Раскладка

    /// Ширина колонки на iPad: карточки не растягиваются на весь экран (владелец, 18.09).
    static let readableWidth: CGFloat = 720
    /// Ширина кнопок и коротких форм на iPad: широкая кнопка во весь экран читается хуже (C-0028, ADR-049).
    static let controlWidth: CGFloat = 460

    // MARK: Знак Inly

    /// Знак в строке и в шапке экрана.
    static let markInline: CGFloat = 28
    /// Знак в шапке экрана контакта и в списке.
    static let markSession: CGFloat = 44
    /// Знак в шапке листа согласия.
    static let markHeader: CGFloat = 56
    /// Знак на иллюстрации пустого экрана.
    static let markIllustrationSmall: CGFloat = 84

    // MARK: Иконки и строки

    /// Колонка иконки в ряду «иконка + текст» (лист согласия).
    static let iconColumn: CGFloat = 22
    /// Кегль символа фазы разговора (34 pt, растёт с Dynamic Type через `.inlyFont(.phaseSymbol)`).
    static let phaseSymbol: CGFloat = 34
    /// Высота рамки символа фазы разговора.
    static let phaseSymbolFrame: CGFloat = 44
    /// Ширина кнопки-иконки в рамке (обмен языков).
    static let borderedIconWidth: CGFloat = 36
    /// Высота кнопки-иконки в рамке (обмен языков).
    static let borderedIconHeight: CGFloat = 32
    /// Минимальная ширина компактной кнопки покупки (цена или индикатор загрузки).
    static let compactButtonMinWidth: CGFloat = 64
    /// Максимальная высота снимка камеры в карточке.
    static let captureMaxHeight: CGFloat = 220
    /// Аватар-инициалы в строке контакта (2.0, «Общение»).
    static let avatar: CGFloat = 40
    /// Маленький аватар в шапке экрана контакта.
    static let avatarSmall: CGFloat = 32
    /// Крупный аватар на экране звонка и в карточке контакта.
    static let avatarLarge: CGFloat = 88
    /// Круглая кнопка панели звонка (≥ 44 pt доступности; план «Общение» §5 «Доступность»).
    static let callControl: CGFloat = 64
    /// Высота плашки свёрнутого звонка (≥ 44 pt — касание пальцем).
    static let callMiniBar: CGFloat = 44
    /// Своя камера в углу видеозвонка: ширина (портрет 3 : 4, как у мессенджеров).
    static let videoTileWidth: CGFloat = 104
    /// Своя камера в углу видеозвонка: высота.
    static let videoTileHeight: CGFloat = 140
    /// Наименьшая высота строки-действия вне Form (касание пальцем ≥ 44 pt; приёмка TF-3, 13.10).
    static let minTapHeight: CGFloat = 44
    /// Наибольшая высота поля композера чата (дальше — прокрутка внутри поля; 2.0-B, Ф9).
    static let composerMaxLines = 6
    /// Наименьший размер кружка с числом непрочитанных.
    static let unreadBadge: CGFloat = 20
    /// Ширина хвостика пузыря сообщения — и поле от края экрана у пузырей без хвостика (владелец 16.10).
    static let bubbleTail: CGFloat = 6
    /// Высота хвостика пузыря сообщения от верхнего края.
    static let bubbleTailHeight: CGFloat = 12
    /// Фото и видео в пузыре: большая сторона не больше (Ф9b).
    static let bubbleMediaMax: CGFloat = 240
    /// Фото и видео в пузыре: сторона не меньше.
    static let bubbleMediaMin: CGFloat = 120
    /// «Медиа и файлы»: сторона клетки сетки фото и видео (Ф9b).
    static let mediaGridCell: CGFloat = 108
    /// Голосовое в пузыре: ширина дорожки проигрывания.
    static let voiceTrack: CGFloat = 150
    /// Голосовое: толщина дорожки.
    static let voiceTrackHeight: CGFloat = 4
    /// Полоска цитаты в пузыре ответа.
    static let quoteBar: CGFloat = 3
    /// Сторона QR-кода приглашения и ссылки-звонка.
    static let qrCode: CGFloat = 220
    /// Высота окна сканера QR.
    static let qrScanner: CGFloat = 300
    /// Ширина одной кнопки свайпа строки чата (Ф9c).
    static let swipeAction: CGFloat = 72
    /// Толщина обводки выбранной плашки языка.
    static let selectionStroke: CGFloat = 2

    // MARK: Полосы

    /// Высота полосы баланса.
    static let meterBarHeight: CGFloat = 8
    /// Минимальная видимая ширина заполнения полосы баланса (если остаток не нулевой).
    static let meterBarMinVisible: CGFloat = 8
    /// Число столбиков индикатора уровня микрофона.
    static let levelBarCount = 5
    /// Ширина столбика индикатора уровня.
    static let levelBarWidth: CGFloat = 3
    /// Высота первого (самого низкого) столбика.
    static let levelBarBaseHeight: CGFloat = 4
    /// Прирост высоты каждого следующего столбика.
    static let levelBarStep: CGFloat = 3
    /// Общая высота индикатора уровня.
    static let levelMeterHeight: CGFloat = 16
    /// Доля уровня, при которой загорается последний столбик (порог столбика = (i+1)/5 × 0.8).
    static let levelMeterGain: Double = 0.8
    /// Ширина цветной полоски у текущей (крупной) строки перевода.
    static let stripeHero: CGFloat = 4
    /// Ширина цветной полоски у прежних строк перевода.
    static let stripe: CGFloat = 3

    // MARK: Иллюстрации онбординга

    /// Сторона сцены иллюстрации (рисуется в 300 pt и масштабируется).
    static let illustrationCanvas: CGFloat = 300
    /// Минимальная сторона сцены на коротких экранах.
    static let illustrationMin: CGFloat = 180
    /// Предел стороны сцены при крупных (accessibility) размерах текста.
    static let illustrationAccessibilityCap: CGFloat = 200
    /// Доля высоты страницы под сцену.
    static let illustrationHeightFactor: CGFloat = 0.42
    /// Круглый значок с символом на сцене.
    static let illustrationBadge: CGFloat = 64

    // MARK: CarPlay

    /// Кегль значка состояния голосового управления CarPlay (система допускает картинку до 150 × 150 pt; ADR-0011).
    static let carPlayStateSymbol: CGFloat = 80
    /// Сторона шара в состояниях голосового управления CarPlay (≤ 150 pt; 25.09 — шар вместо совы).
    static let carPlayOrb: CGFloat = 120
    /// Шар в шапке вкладки «Разговор» CarPlay (12.10, `CPListTemplateDetailsHeader`).
    static let carPlayHero: CGFloat = 240
    /// Значки примеров и кнопки старта на вкладке «Разговор» CarPlay (12.10).
    static let carPlayListSymbol: CGFloat = 22

    // MARK: Код-пароль (C-0047)

    /// Кнопка цифры на экране кода-пароля.
    static let pinKey: CGFloat = 72
    /// Точка введённой цифры кода-пароля.
    static let pinDot: CGFloat = 14
}
