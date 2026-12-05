/*
 * GroupJoinUiState.kt
 * Inly Android · Общение · Группы · Состояние вступления
 *
 * Что делает: описывает вступление по ссылке: название и число участников группы, «я уже участник», заявка ждёт
 * одобрения, отказ и ключ чата вступившего.
 * Зачем: по ссылке видно, куда вступаешь, до нажатия «Вступить» (ADR-028, ADR-071).
 * Связи: строит GroupJoinViewModel; показывает GroupJoinScreen.
 */

package chat.inly.messenger.features.communication.groups

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText

/**
 * Состояние вступления по ссылке.
 *
 * @property isLoading превью ссылки ещё загружается.
 * @property title название группы; `null` — превью не загрузилось.
 * @property memberCount участников группы.
 * @property isMember я уже в группе: показывается «Открыть чат».
 * @property pending заявка отправлена и ждёт одобрения админа.
 * @property error текст отказа; `null` — ошибки нет.
 * @property chatKey ключ чата группы, в которую я вступил; `null` — вступления не было.
 */
@Immutable
public data class GroupJoinUiState(
    val isLoading: Boolean = true,
    val title: String? = null,
    val memberCount: Int = 0,
    val isMember: Boolean = false,
    val pending: Boolean = false,
    val error: UiText? = null,
    val chatKey: String? = null,
) {
    /** Число участников формой множественного числа. */
    public val countText: UiText get() = memberCountText(memberCount)
}
