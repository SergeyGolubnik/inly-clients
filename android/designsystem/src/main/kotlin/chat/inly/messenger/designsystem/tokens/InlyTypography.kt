/*
 * InlyTypography.kt
 * Inly Android · Кит «Sova» · Токены
 *
 * Что делает: хранит стили текста кита — кегль, интерлиньяж, насыщенность и разрядку каждого стиля iOS.
 * Зачем: экраны берут стиль через `InlyTheme.typography` и не пишут размеры шрифта сами (правило R3); кегли заданы
 * в sp и растут с системной настройкой размера шрифта, как Dynamic Type на iOS.
 * Связи: отдаёт InlyTheme; используют InlyText и все компоненты кита; аналог iOS — InlyTextStyle.swift.
 *
 * Кегли и интерлиньяж — системные стили iOS при стандартном размере (body 17/22); мелкие стили — на единицу крупнее
 * (footnote 14, caption 13, caption2 12): подсказки и время читались с трудом (C-0126).
 * Скруглённой гарнитуры (`.rounded` у крупных заголовков iOS) в системе Android нет — заголовки идут обычной.
 */

package chat.inly.messenger.designsystem.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Стили текста кита.
 *
 * @property fontFamily гарнитура всех стилей; по умолчанию — системная.
 * @property bold «Жирный текст» (C-0126, ADR-116): каждая насыщенность на ступень выше.
 */
@Immutable
public class InlyTypography(
    public val fontFamily: FontFamily = FontFamily.Default,
    public val bold: Boolean = false,
) {
    /** 42 bold — заголовок «Разговор». */
    public val heroDisplay: TextStyle = textStyle(size = 42, line = 48, weight = FontWeight.Bold)

    /** 34 semibold — сумма баланса. */
    public val amountDisplay: TextStyle = textStyle(size = 34, line = 41, weight = FontWeight.SemiBold)

    /** 28 bold — заголовок страницы онбординга. */
    public val pageTitle: TextStyle = textStyle(size = 28, line = 34, weight = FontWeight.Bold)

    /** 22 bold — заголовок экрана «Перевод» и текущая строка перевода. */
    public val screenTitle: TextStyle = textStyle(size = 22, line = 28, weight = FontWeight.Bold)

    /** 22 semibold — заголовок листа согласия. */
    public val sheetTitle: TextStyle = textStyle(size = 22, line = 28, weight = FontWeight.SemiBold)

    /** 17 semibold — заголовки карточек, главная кнопка, название пакета. */
    public val headline: TextStyle = textStyle(size = 17, line = 22, weight = FontWeight.SemiBold)

    /** 17 — обычный текст. */
    public val body: TextStyle = textStyle(size = 17, line = 22)

    /** 17 semibold — подпись кнопок (согласие, онбординг, покупка) и прежние строки перевода. */
    public val bodyEmphasized: TextStyle = textStyle(size = 17, line = 22, weight = FontWeight.SemiBold)

    /** 16 — пункты согласия, причина paywall, текст для собеседника. */
    public val callout: TextStyle = textStyle(size = 16, line = 21)

    /** 15 — статус, строки «ключ — значение», тихие кнопки. */
    public val subheadline: TextStyle = textStyle(size = 15, line = 20)

    /** 15 semibold — название языка на плашке, статус переводчика. */
    public val subheadlineEmphasized: TextStyle = textStyle(size = 15, line = 20, weight = FontWeight.SemiBold)

    /** 14 — подвал согласия, статус настройки, баннер. */
    public val footnote: TextStyle = textStyle(size = 14, line = 19)

    /** 14 semibold — подпись действия в баннере. */
    public val footnoteEmphasized: TextStyle = textStyle(size = 14, line = 19, weight = FontWeight.SemiBold)

    /** 13 — подсказки и юридические ссылки. */
    public val caption: TextStyle = textStyle(size = 13, line = 17)

    /** 13 bold — надзаголовки секций. */
    public val captionBold: TextStyle = textStyle(size = 13, line = 17, weight = FontWeight.Bold)

    /** 12 bold с разрядкой 2 — словесный знак «SOVA». */
    public val wordmark: TextStyle = textStyle(size = 12, line = 16, weight = FontWeight.Bold, tracking = 2)

    /** 12 — мета-строки. */
    public val caption2: TextStyle = textStyle(size = 12, line = 15)

    /** 12 semibold — чип и подпись говорящего. */
    public val caption2Semibold: TextStyle = textStyle(size = 12, line = 15, weight = FontWeight.SemiBold)

    /** 12 bold — бейдж «LIVE» и роль в реплике. */
    public val caption2Bold: TextStyle = textStyle(size = 12, line = 15, weight = FontWeight.Bold)

    /** Стиль по его имени из `InlyTextStyle`. */
    @Suppress("CyclomaticComplexMethod") // ветка на каждый стиль: полноту перечисления проверяет компилятор
    public fun style(style: InlyTextStyle): TextStyle = when (style) {
        InlyTextStyle.HERO_DISPLAY -> heroDisplay
        InlyTextStyle.AMOUNT_DISPLAY -> amountDisplay
        InlyTextStyle.PAGE_TITLE -> pageTitle
        InlyTextStyle.SCREEN_TITLE -> screenTitle
        InlyTextStyle.SHEET_TITLE -> sheetTitle
        InlyTextStyle.HEADLINE -> headline
        InlyTextStyle.BODY -> body
        InlyTextStyle.BODY_EMPHASIZED -> bodyEmphasized
        InlyTextStyle.CALLOUT -> callout
        InlyTextStyle.SUBHEADLINE -> subheadline
        InlyTextStyle.SUBHEADLINE_EMPHASIZED -> subheadlineEmphasized
        InlyTextStyle.FOOTNOTE -> footnote
        InlyTextStyle.FOOTNOTE_EMPHASIZED -> footnoteEmphasized
        InlyTextStyle.CAPTION -> caption
        InlyTextStyle.CAPTION_BOLD -> captionBold
        InlyTextStyle.WORDMARK -> wordmark
        InlyTextStyle.CAPTION2 -> caption2
        InlyTextStyle.CAPTION2_SEMIBOLD -> caption2Semibold
        InlyTextStyle.CAPTION2_BOLD -> caption2Bold
    }

    /** Собирает стиль: кегль и интерлиньяж в sp, насыщенность, разрядка в sp. */
    private fun textStyle(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: Int = 0): TextStyle =
        TextStyle(
            fontFamily = fontFamily,
            fontSize = size.sp,
            lineHeight = line.sp,
            fontWeight = when {
                !bold -> weight
                weight == FontWeight.Normal -> FontWeight.SemiBold
                else -> FontWeight.ExtraBold
            },
            letterSpacing = tracking.sp,
        )
}
