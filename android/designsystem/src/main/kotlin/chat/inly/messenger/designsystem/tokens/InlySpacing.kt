/*
 * InlySpacing.kt
 * Inly Android · Кит «Sova» · Токены
 *
 * Что делает: шкала отступов и промежутков с семантическими синонимами — значения iOS в dp.
 * Зачем: экраны не пишут числа в `padding` и `spacedBy` (правило R3).
 * Связи: компоненты кита и экраны; аналог iOS — InlySpacing.swift.
 */

package chat.inly.messenger.designsystem.tokens

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Отступы кита: шкала `xxxs…screen` и семантические имена для повторяющихся мест. */
public object InlySpacing {
    /** 2 dp: между ролью и языком на плашке, между столбиками индикатора. */
    public val xxxs: Dp = 2.dp

    /** 4 dp: между подписью и текстом реплики или строки перевода. */
    public val xxs: Dp = 4.dp

    /** 6 dp: между строками заметок-подвала, значками стрелок иллюстрации. */
    public val xs: Dp = 6.dp

    /** 8 dp: промежуток в чипах и баннере. */
    public val s: Dp = 8.dp

    /** 10 dp: шапка экрана, блок заголовка. */
    public val sm: Dp = 10.dp

    /** 12 dp: строки карточек, ряд «иконка — текст», промежуток «ключ — значение». */
    public val m: Dp = 12.dp

    /** 14 dp: карточка маршрута, пакеты в paywall, строки перевода. */
    public val ml: Dp = 14.dp

    /** 16 dp: карточка разговора, ряд действий карточки ошибки, верх онбординга. */
    public val l: Dp = 16.dp

    /** 18 dp: внутренний отступ карточки, промежуток листа согласия, ссылки юридических документов. */
    public val xl: Dp = 18.dp

    /** 20 dp: промежуток секций «Перевода» и paywall, боковой отступ шапки онбординга. */
    public val xxl: Dp = 20.dp

    /** 22 dp: промежуток между картинкой и текстом страницы онбординга. */
    public val xxxl: Dp = 22.dp

    /** 24 dp: отступ экрана и промежуток секций «Разговора». */
    public val screen: Dp = 24.dp

    /** 40 dp: место под точки пейджера онбординга. */
    public val pageDotsInset: Dp = 40.dp

    /** Боковое поле экранов вкладок (5): как WhatsApp и iOS `screenSide`; внутри карточек отступ свой. */
    public val screenSide: Dp = 5.dp

    /** Внутренний отступ карточки `InlyCard` (18). */
    public val cardPadding: Dp = xl

    /** Отступ содержимого экрана и листа (24). */
    public val screenPadding: Dp = screen

    /** Минимальный зазор между ключом и значением в строке «ключ — значение» (12). */
    public val keyValueGap: Dp = m

    /** Горизонтальный отступ подписи кнопки (16). */
    public val buttonHorizontal: Dp = l

    /** Горизонтальный отступ чипа (8). */
    public val chipHorizontal: Dp = s

    /** Вертикальный отступ чипа (3) — единственное нечётное значение, как на iOS. */
    public val chipVertical: Dp = 3.dp

    /** Горизонтальный отступ бейджа «LIVE» (10). */
    public val badgeHorizontal: Dp = sm

    /** Вертикальный отступ бейджа «LIVE» (6). */
    public val badgeVertical: Dp = xs

    /** Внутренний отступ встроенного баннера (12). */
    public val bannerPadding: Dp = m
}
