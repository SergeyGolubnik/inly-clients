/*
 * InlyOpacity.kt
 * Inly Android · Кит «Sova» · Токены
 *
 * Что делает: хранит прозрачности кита — значения iOS.
 * Зачем: экраны не пишут числа в `alpha`; одинаковые роли — одинаковые значения.
 * Связи: чип, бейдж, баннер, кнопки, строка реплики, иллюстрации онбординга; аналог iOS — InlyOpacity.swift.
 */

package chat.inly.messenger.designsystem.tokens

/** Прозрачности кита (0…1). */
public object InlyOpacity {
    /** Заливка бейджа «LIVE» цветом акцента. */
    public const val badgeFill: Float = 0.14f

    /** Заливка чипа цветом тона («популярный»). */
    public const val chipFill: Float = 0.18f

    /** Заливка встроенного баннера (низкий баланс). */
    public const val bannerFill: Float = 0.12f

    /** Частичный (ещё идущий) ответ ассистента. */
    public const val partial: Float = 0.75f

    /** Подпись роли над названием языка на плашке. */
    public const val chipRoleLabel: Float = 0.8f

    /** Плашка языка в автоматическом режиме (не принудительная). */
    public const val languageChipIdle: Float = 0.85f

    /** Плашка языка, выбранная принудительно. */
    public const val languageChipForced: Float = 1f

    /** Центр радиального свечения на иллюстрациях онбординга. */
    public const val glowCenter: Float = 0.45f

    /** Край радиального свечения (полностью прозрачный). */
    public const val glowEdge: Float = 0f

    /** Недоступная кнопка или переключатель: заливка и подпись бледнеют. */
    public const val disabled: Float = 0.38f

    /** Затемнение видео собеседника под текстом звонка (имя, таймер, панель). */
    public const val videoScrim: Float = 0.55f
}
