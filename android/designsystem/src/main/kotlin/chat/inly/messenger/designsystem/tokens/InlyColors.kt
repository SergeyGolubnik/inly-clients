/*
 * InlyColors.kt
 * Inly Android · Кит «Sova» · Токены
 *
 * Что делает: даёт все цвета приложения по ролям в двух палитрах — тёмной (палитра D из iOS,
 * DesignSystem.xcassets/Colors) и светлой.
 * Зачем: один источник цвета; экраны не пишут `Color(…)` сами (правило R3) и берут цвет через `InlyTheme.colors`.
 * Связи: палитру выбирает InlyTheme; используют все компоненты кита; аналог iOS — InlyColor.swift.
 *
 * Тёмная палитра — точные значения iOS. Светлой на iOS нет (там приложение только тёмное): она выведена здесь
 * из тёмной с контрастом текста не ниже 4.5:1 и ждёт подтверждения владельца (ADR-A18).
 */

package chat.inly.messenger.designsystem.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Цвета кита по ролям.
 *
 * @property accent акцент бренда: главная кнопка, иконки пунктов, полоса баланса, статус «в порядке».
 * @property screenBackground фон экранов и листов.
 * @property onAccent подпись на акценте у главной кнопки «Разговора» и «Перевода», плашки языков.
 * @property onAccentDeep подпись на акценте у остальных кнопок (согласие, онбординг, покупка) и значки иллюстраций.
 * @property languageUser язык пользователя (коралл); он же — низкий баланс, остановка, причина paywall.
 * @property languageOther язык собеседника (охра); он же — чип «популярный».
 * @property surfaceCard заливка карточки поверх фона.
 * @property surfaceCardStroke обводка карточки.
 * @property controlFill заливка второстепенной кнопки и кнопки-иконки в рамке.
 * @property progressTrack трек полосы баланса.
 * @property levelMeterInactive неактивный столбик индикатора уровня микрофона.
 * @property wordmark словесный знак «SOVA» в шапке «Разговора».
 * @property selectionStroke обводка выбранной (принудительной) плашки языка.
 * @property illustrationDevice корпус телефона на иллюстрациях онбординга.
 * @property textPrimary основной текст.
 * @property textSecondary вторичный текст: подсказки, подписи, тихие кнопки.
 * @property warning предупреждение: статус «не настроено», ошибки карточек.
 * @property error ошибка и необратимое действие.
 */
@Immutable
@Suppress("LongParameterList") // палитра — плоский список ролей; группировка только спрятала бы имена токенов iOS
public class InlyColors(
    public val accent: Color,
    public val screenBackground: Color,
    public val onAccent: Color,
    public val onAccentDeep: Color,
    public val languageUser: Color,
    public val languageOther: Color,
    public val surfaceCard: Color,
    public val surfaceCardStroke: Color,
    public val controlFill: Color,
    public val progressTrack: Color,
    public val levelMeterInactive: Color,
    public val wordmark: Color,
    public val selectionStroke: Color,
    public val illustrationDevice: Color,
    public val textPrimary: Color,
    public val textSecondary: Color,
    public val warning: Color,
    public val error: Color,
) {
    /** Цвет тона компонента (чип, бейдж, баннер, главная кнопка). */
    public fun tone(tone: InlyTone): Color = when (tone) {
        InlyTone.ACCENT -> accent
        InlyTone.USER -> languageUser
        InlyTone.OTHER -> languageOther
        InlyTone.WARNING -> warning
    }

    /** Готовые палитры. */
    public companion object {
        /** Палитра темы [dark]; [contrast] — «Высокий контраст» (C-0126, ADR-116). */
        public fun of(dark: Boolean, contrast: Boolean = false): InlyColors = when {
            dark && contrast -> darkContrast
            dark -> this.dark
            contrast -> lightContrast
            else -> light
        }

        /** Тёмная с высоким контрастом: чёрный фон, белый текст, видимые границы; весь текст ≥ 7:1 (WCAG AAA). */
        public val darkContrast: InlyColors = InlyColors(
            accent = Color(0xFFA6EBCB),
            screenBackground = Color(0xFF000000),
            onAccent = Color(0xFF000000),
            onAccentDeep = Color(0xFF000000),
            languageUser = Color(0xFFFFB39F),
            languageOther = Color(0xFFFFD766),
            surfaceCard = Color(0xFF0C1411),
            surfaceCardStroke = Color(0xFF8CA398),
            controlFill = Color(0x66767680),
            progressTrack = Color(0x40FFFFFF),
            levelMeterInactive = Color(0x59FFFFFF),
            wordmark = Color(0xFFFFFFFF),
            selectionStroke = Color(0xFFFFFFFF),
            illustrationDevice = Color(0xFFFFFFFF),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFD3E2DA),
            warning = Color(0xFFFFC266),
            error = Color(0xFFFFB4AB),
        )

        /** Светлая с высоким контрастом: белый фон, чёрный текст, видимые границы; весь текст ≥ 7:1. */
        public val lightContrast: InlyColors = InlyColors(
            accent = Color(0xFF0B3B2C),
            screenBackground = Color(0xFFFFFFFF),
            onAccent = Color(0xFFFFFFFF),
            onAccentDeep = Color(0xFFFFFFFF),
            languageUser = Color(0xFF7E2412),
            languageOther = Color(0xFF543E00),
            surfaceCard = Color(0xFFFFFFFF),
            surfaceCardStroke = Color(0xFF4B6159),
            controlFill = Color(0x33767680),
            progressTrack = Color(0x400A1316),
            levelMeterInactive = Color(0x590A1316),
            wordmark = Color(0xFF000000),
            selectionStroke = Color(0xFF000000),
            illustrationDevice = Color(0xFF000000),
            textPrimary = Color(0xFF000000),
            textSecondary = Color(0xFF253530),
            warning = Color(0xFF663400),
            error = Color(0xFF7A1F17),
        )

        /** Тёмная палитра «Контур» (ADR-035): акцент #79CBA6 на фоне #0C1411. */
        public val dark: InlyColors = InlyColors(
            accent = Color(0xFF79CBA6),
            screenBackground = Color(0xFF0C1411),
            onAccent = Color(0xFF07231A),
            onAccentDeep = Color(0xFF07231A),
            languageUser = Color(0xFFF28A70),
            languageOther = Color(0xFFDFB040),
            surfaceCard = Color(0xFF131F1A),
            surfaceCardStroke = Color(0xFF24332C),
            controlFill = Color(0x3D767680),
            progressTrack = Color(0x14FFFFFF),
            levelMeterInactive = Color(0x26FFFFFF),
            wordmark = Color(0xFFE8F0EB),
            selectionStroke = Color(0xFFE8F0EB),
            illustrationDevice = Color(0xEBFFFFFF),
            textPrimary = Color(0xFFE8F0EB),
            textSecondary = Color(0xFF9DB3A8),
            warning = Color(0xFFFF9F0A),
            error = Color(0xFFE08B80),
        )

        /**
         * Светлая палитра: те же роли на светлом фоне. Акцент, коралл, охра и предупреждение затемнены, а вторичный
         * текст плотнее, чем системный серый iOS: все цвета текста читаются на фоне и на карточке с контрастом
         * ≥ 4.5:1 (проверено расчётом 26.10); сова — тёмный силуэт со светлыми окошками. Выбор темы — Настройки →
         * «Оформление» (запрос владельца 26.10, ADR-A18).
         */
        public val light: InlyColors = InlyColors(
            accent = Color(0xFF17513F),
            screenBackground = Color(0xFFF3F6F4),
            onAccent = Color(0xFFFFFFFF),
            onAccentDeep = Color(0xFFFFFFFF),
            languageUser = Color(0xFFB9452E),
            languageOther = Color(0xFF856300),
            surfaceCard = Color(0xFFFFFFFF),
            surfaceCardStroke = Color(0xFFCCD8D2),
            controlFill = Color(0x1F767680),
            progressTrack = Color(0x140A1316),
            levelMeterInactive = Color(0x260A1316),
            wordmark = Color(0xFF10201A),
            selectionStroke = Color(0xFF10201A),
            illustrationDevice = Color(0xEB0A1316),
            textPrimary = Color(0xFF10201A),
            textSecondary = Color(0xFF4B6159),
            warning = Color(0xFF9E5200),
            error = Color(0xFF9C3A31),
        )
    }
}
