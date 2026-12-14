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
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText

/**
 * Состояние вступления по ссылке.
 *
 * @property isLoading превью ссылки ещё загружается.
 * @property title название группы; `null` — превью не загрузилось.
 * @property groupId идентификатор группы или канала из превью; `null` — превью не загрузилось.
 * @property memberCount участников группы или активных в канале.
 * @property isChannel по ссылке канал (C-0073), а не группа.
 * @property joinApproval вступление по ссылке — с одобрением автора.
 * @property isMember я уже в группе: показывается «Открыть чат».
 * @property pending заявка отправлена и ждёт одобрения админа.
 * @property error текст отказа; `null` — ошибки нет.
 * @property chatKey ключ чата группы, в которую я вступил; `null` — вступления не было.
 */
@Immutable
public data class GroupJoinUiState(
    val isLoading: Boolean = true,
    val title: String? = null,
    val groupId: String? = null,
    val memberCount: Int = 0,
    val isChannel: Boolean = false,
    val joinApproval: Boolean = false,
    val isMember: Boolean = false,
    val pending: Boolean = false,
    val error: UiText? = null,
    val chatKey: String? = null,
) {
    /** Число участников группы или нейтральный счётчик канала: сервер считает всех активных, включая авторов. */
    public val countText: UiText
        get() = if (isChannel) {
            UiText.Res(R.string.channels_join_member_count, memberCount)
        } else {
            memberCountText(memberCount)
        }
}
