/*
 * InlyTone.kt
 * Inly Android · Кит «Sova» · Токены
 *
 * Что делает: перечисляет смысловые тона компонента — акцент, язык пользователя, язык собеседника, предупреждение.
 * Зачем: чип, бейдж, баннер и кнопки принимают тон, а не произвольный цвет.
 * Связи: цвет тона отдаёт InlyColors.tone; используют InlyChip, InlyBadge, InlyInlineBanner, InlyPrimaryButton.
 */

package chat.inly.messenger.designsystem.tokens

/** Тон компонента. */
public enum class InlyTone {
    /** Фирменный акцент. */
    ACCENT,

    /** Язык пользователя (коралл): низкий баланс, остановка. */
    USER,

    /** Язык собеседника (охра): чип «популярный». */
    OTHER,

    /** Предупреждение (оранжевый). */
    WARNING,
}
