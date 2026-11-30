/*
 * InviteListUiState.kt
 * Inly Android · Общение · Приглашение · Состояние
 *
 * Что делает: описывает лист «Мои приглашения»: строки действующих кодов, загрузку, текст ошибки и вопрос «Отозвать?».
 * Зачем: лист выбирает по состоянию, что показать (строки, «Действующих приглашений нет», ошибку с «Повторить»), и не
 * хранит логику (MVVM).
 * Связи: строит InviteListViewModel; показывает InviteListSheet.
 */

package chat.inly.messenger.features.communication.invite

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.models.communication.ActiveInvite

/**
 * Состояние листа «Мои приглашения».
 *
 * @property isLoading список загружается.
 * @property isLoaded список хотя бы раз загружен: до этого «пусто» не показывается.
 * @property items действующие приглашения, новые сверху.
 * @property error текст последней ошибки; `null` — ошибки нет.
 * @property confirmRevoke код, у которого спросили «Отозвать?»; `null` — вопрос не задан.
 * @property isRevoking код отзывается: кнопки строк ждут ответа сервера.
 */
@Immutable
public data class InviteListUiState(
    val isLoading: Boolean = false,
    val isLoaded: Boolean = false,
    val items: List<ActiveInvite> = emptyList(),
    val error: UiText? = null,
    val confirmRevoke: String? = null,
    val isRevoking: Boolean = false,
)
