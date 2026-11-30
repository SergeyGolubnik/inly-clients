/*
 * InlyMotion.kt
 * Inly Android · Кит «Sova» · Токены
 *
 * Что делает: анимации и задержки интерфейса — значения iOS.
 * Зачем: экраны не пишут длительности и кривые сами.
 * Связи: перелистывание онбординга, запрос оценки; аналог iOS — InlyMotion.swift.
 */

package chat.inly.messenger.designsystem.tokens

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween

/** Анимации и задержки кита. */
public object InlyMotion {
    /** Длительность перелистывания страницы онбординга, мс. */
    public const val pageTurnMillis: Int = 350

    /** Пауза перед карточкой оценки после удачной сессии, мс. */
    public const val reviewPromptDelayMillis: Long = 1_000

    /** Перелистывание страницы онбординга. */
    public fun <T> pageTurn(): TweenSpec<T> = tween(durationMillis = pageTurnMillis, easing = EaseInOut)
}
