/*
 * InlyRadius.kt
 * Inly Android · Кит «Sova» · Токены
 *
 * Что делает: хранит радиусы скругления кита (значения iOS в dp) и готовые формы по ним.
 * Зачем: экраны не пишут `RoundedCornerShape(…)` и числа радиусов сами (правило R3).
 * Связи: карточка, баннер, снимок, плашки языков, индикатор уровня, иллюстрации; аналог iOS — InlyRadius.swift.
 */

package chat.inly.messenger.designsystem.tokens

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Радиусы скругления и формы кита. */
public object InlyRadius {
    /** Столбик индикатора уровня микрофона. */
    public val meterBar: Dp = 1.dp

    /** Цветная полоска слева от строки перевода. */
    public val stripe: Dp = 2.dp

    /** Плашка языка в переводчике; поле ввода. */
    public val languageChip: Dp = 10.dp

    /** Снимок камеры в карточке «Разговора». */
    public val capture: Dp = 12.dp

    /** Встроенный баннер (низкий баланс). */
    public val banner: Dp = 14.dp

    /** Карточка `InlyCard`. */
    public val card: Dp = 20.dp

    /** Экран телефона на иллюстрации онбординга. */
    public val illustrationScreen: Dp = 10.dp

    /** Корпус телефона на иллюстрации онбординга. */
    public val illustrationDevice: Dp = 14.dp

    /** «Облачко» и туловище человечка на иллюстрации онбординга. */
    public val illustrationBubble: Dp = 18.dp

    /** Пунктирная рамка «кадра» на иллюстрации онбординга. */
    public val illustrationFrame: Dp = 22.dp

    /** Форма столбика индикатора уровня. */
    public val meterBarShape: Shape = RoundedCornerShape(meterBar)

    /** Форма цветной полоски строки перевода. */
    public val stripeShape: Shape = RoundedCornerShape(stripe)

    /** Форма плашки языка и поля ввода. */
    public val languageChipShape: Shape = RoundedCornerShape(languageChip)

    /** Форма снимка камеры. */
    public val captureShape: Shape = RoundedCornerShape(capture)

    /** Форма встроенного баннера. */
    public val bannerShape: Shape = RoundedCornerShape(banner)

    /** Форма карточки. */
    public val cardShape: Shape = RoundedCornerShape(card)

    /** Форма корпуса телефона на иллюстрации. */
    public val illustrationDeviceShape: Shape = RoundedCornerShape(illustrationDevice)

    /** Форма экрана телефона на иллюстрации. */
    public val illustrationScreenShape: Shape = RoundedCornerShape(illustrationScreen)

    /** Форма «облачка» на иллюстрации. */
    public val illustrationBubbleShape: Shape = RoundedCornerShape(illustrationBubble)

    /** Капсула: кнопки, чип, бейдж, полоса баланса. */
    public val capsule: Shape = RoundedCornerShape(percent = 50)

    /** Круг: значки иллюстраций. */
    public val circle: Shape = CircleShape
}
