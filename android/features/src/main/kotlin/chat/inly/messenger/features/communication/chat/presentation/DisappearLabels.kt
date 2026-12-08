/*
 * DisappearLabels.kt
 * Inly Android · Features · Чат · Представление
 *
 * Что делает: сроки исчезающих сообщений (C-0068, ADR-075) — список выбора и подпись срока («1 день», «Выкл.»).
 * Зачем: одна подпись для листа выбора, инфо группы и сервисной строки ленты; неизвестный срок от будущих сборок
 * показывается днями, а не теряется.
 * Связи: пользуются лист выбора таймера, инфо группы и строка таймера в ленте; аналог на iOS — Ф5 C-0068.
 */

package chat.inly.messenger.features.communication.chat.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText

/** Сроки исчезающих. */
public object DisappearLabels {
    /** Сутки, секунды. */
    public const val DAY: Int = 86_400

    /** Неделя, секунды. */
    public const val WEEK: Int = 604_800

    /** 30 дней, секунды. */
    public const val MONTH: Int = 2_592_000

    /** Варианты листа выбора по порядку: выкл., 1 день, 7 дней, 30 дней (protocol/groups.md). */
    public val CHOICES: List<Int> = listOf(0, DAY, WEEK, MONTH)

    /** Подпись срока [seconds]: «Выкл.», «1 день», «7 дней», «30 дней»; иной срок — «N дн.» сырыми днями. */
    public fun label(seconds: Int): UiText = when (seconds) {
        0 -> UiText.Res(R.string.chat_disappear_off)
        DAY -> UiText.Res(R.string.chat_disappear_day)
        WEEK -> UiText.Res(R.string.chat_disappear_week)
        MONTH -> UiText.Res(R.string.chat_disappear_month)
        else -> UiText.Raw("⏱ ${(seconds + DAY - 1) / DAY}d")
    }
}
