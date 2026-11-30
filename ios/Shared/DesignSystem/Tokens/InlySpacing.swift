//
//  InlySpacing.swift
//  Inly · Кит «Sova» · Токены
//
//  Что делает: шкала отступов и промежутков (spacing стеков, padding) с семантическими синонимами.
//  Зачем: экраны не пишут числа в `.padding`/`spacing:` (ADR-0009); значения — ровно те, что сейчас в коде.
//  Связи: компоненты кита и экраны после фазы 4.
//

import CoreGraphics

/// Отступы кита. Шкала `xxxs…xxxl` + семантические имена для повторяющихся мест.
enum InlySpacing {
    // MARK: Шкала

    /// 2 pt: между ролью и языком на плашке, между столбиками индикатора, верх совы на часах.
    static let xxxs: CGFloat = 2
    /// 4 pt: между подписью и текстом реплики/строки перевода, отступ часов по бокам.
    static let xxs: CGFloat = 4
    /// 6 pt: между строками заметок-подвала, реплики на часах, дополнительная высота кнопки онбординга.
    static let xs: CGFloat = 6
    /// 8 pt: промежуток в чипах и баннере, отступ компактной карточки часов.
    static let s: CGFloat = 8
    /// 10 pt: шапка экрана, блок заголовка, вертикальный отступ главной кнопки.
    static let sm: CGFloat = 10
    /// 12 pt: строки карточек, ряд иконка-текст, промежуток ключ-значение.
    static let m: CGFloat = 12
    /// 14 pt: карточка маршрута, пакеты в paywall, строки перевода.
    static let ml: CGFloat = 14
    /// 16 pt: карточка разговора, ряд действий карточки ошибки, верх онбординга.
    static let l: CGFloat = 16
    /// 18 pt: внутренний отступ карточки, промежуток листа согласия, ссылки юр. документов.
    static let xl: CGFloat = 18
    /// 20 pt: промежуток секций «Перевода» и paywall, боковой отступ шапки онбординга.
    static let xxl: CGFloat = 20
    /// 22 pt: промежуток между картинкой и текстом страницы онбординга.
    static let xxxl: CGFloat = 22
    /// 24 pt: отступ экрана и промежуток секций «Разговора».
    static let screen: CGFloat = 24
    /// 40 pt: место под точки пейджера онбординга.
    static let pageDotsInset: CGFloat = 40

    // MARK: Семантика

    /// Внутренний отступ карточки `.inlyCard()` (18).
    static let cardPadding: CGFloat = xl
    /// Отступ содержимого экрана и листа (24).
    static let screenPadding: CGFloat = screen
    /// Минимальный зазор между ключом и значением в строке «ключ — значение» (12).
    static let keyValueGap: CGFloat = m
    /// Вертикальный отступ подписи главной кнопки размера `.hero` (10).
    static let buttonHeroVertical: CGFloat = sm
    /// Вертикальный отступ подписи главной кнопки размера `.tall` (онбординг, 6).
    static let buttonTallVertical: CGFloat = xs
    /// Горизонтальный отступ чипа (8).
    static let chipHorizontal: CGFloat = s
    /// Вертикальный отступ чипа (3) — единственное нечётное значение, держим как есть.
    static let chipVertical: CGFloat = 3
    /// Горизонтальный отступ бейджа «LIVE» (10).
    static let badgeHorizontal: CGFloat = sm
    /// Вертикальный отступ бейджа «LIVE» (6).
    static let badgeVertical: CGFloat = xs
    /// Внутренний отступ встроенного баннера (12).
    static let bannerPadding: CGFloat = m
    /// Боковые поля экранов по всему приложению — во всю ширину, не больше 5 pt (владелец 15.10).
    static let screenSide: CGFloat = 5
    /// Поля чата слева и справа — окно во всю ширину, как в WhatsApp (владелец 15.10).
    static let chatSideInset: CGFloat = screenSide
    /// Отступ пузыря от противоположного края — предельная ширина пузыря как до 15.10 (24 + 24 + 24 − 5 − 5).
    static let bubbleOppositeInset: CGFloat = 62
    /// Голосовое: сдвиг пальца влево от микрофона до отмены записи (Ф9b).
    static let voiceCancelDistance: CGFloat = 90
    /// Голосовое: сдвиг пальца вверх до «замка».
    static let voiceLockDistance: CGFloat = 70
    /// Сдвиг пузыря свайпом до срабатывания «Ответить» / «Переслать».
    static let messageSwipeThreshold: CGFloat = 56
    /// Поле строки в карточке-списке `.inlyCard(.list)` слева и справа (16; Ф9c).
    static let listRowHorizontal: CGFloat = l
    /// Отступ разделителя строк контактов: под текстом, не под аватаром (поле + аватар + промежуток; Ф9c).
    static let listDividerInset: CGFloat = l + InlySize.avatar + m
    /// Добавка к нижнему отступу панелей управления у края экрана — композер чата, кнопки звонка (12; владелец 15.10:
    /// «очень близко к нижнему краю»).
    static let bottomControls: CGFloat = m
    /// Подъём кнопок экрана «Звонок завершён» над нижним краем сверх `bottomControls` (24; владелец 19.10: «нижние
    /// кнопки близко к низу экрана, неудобно»; экран звонка идёт под полоску «Домой»).
    static let callEndedActionsLift: CGFloat = screen
}
