/*
 * InviteListViewModel.kt
 * Inly Android · Общение · Приглашение · ViewModel
 *
 * Что делает: ведёт лист «Мои приглашения»: загружает действующие коды при каждом открытии, спрашивает подтверждение
 * перед отзывом, отзывает код и убирает строку; отказ показывает текстом, строку оставляет.
 * Зачем: у человека может быть несколько живых кодов (для разных людей), и старый нужно отозвать, не теряя «Мой QR»
 * (iOS 2.0, «Мои приглашения»).
 * Связи: пользуется CommunicationService; показывает InviteListSheet; создаётся InviteViewModel, который даёт область
 * корутин экрана и узнаёт об отзыве своего кода (`onInviteRevoked`).
 */

package chat.inly.messenger.features.communication.invite

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.communication.CommunicationFailure
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.communication.CommunicationService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel листа «Мои приглашения».
 *
 * @property communication приглашения устройства.
 * @property scope область корутин экрана: лист живёт, пока открыт экран «Добавить контакт».
 * @param onRevoked код отозван — экран «Мой QR» решает, не выдать ли новый.
 */
public class InviteListViewModel(
    private val communication: CommunicationService,
    private val scope: CoroutineScope,
    private val onRevoked: (String) -> Unit = {},
) {
    /** Состояние листа. */
    private val state = MutableStateFlow(InviteListUiState())

    /** Состояние листа только для чтения. */
    public val uiState: StateFlow<InviteListUiState> = state.asStateFlow()

    /** Лист открыт: список загружается заново при каждом открытии. */
    public fun onAppear() {
        load()
    }

    /** «Повторить» после отказа. */
    public fun onRetry() {
        load()
    }

    /** «Отозвать» у строки [code]: сперва вопрос «Отозвать приглашение?». */
    public fun onRevokeClick(code: String) {
        state.update { it.copy(confirmRevoke = code, error = null) }
    }

    /** Вопрос закрыт без отзыва: строка остаётся. */
    public fun onRevokeDismiss() {
        state.update { it.copy(confirmRevoke = null) }
    }

    /** Подтверждено: код отзывается, строка исчезает; отказ — текст ошибки, строка остаётся. */
    public fun onRevokeConfirm() {
        // Код, по которому ответили «Отозвать»; без вопроса делать нечего.
        val code = state.value.confirmRevoke ?: return
        state.update { it.copy(confirmRevoke = null, isRevoking = true) }
        scope.launch {
            when (val result = communication.revokeInvite(code)) {
                is CommunicationResult.Done -> {
                    state.update { own ->
                        own.copy(
                            isRevoking = false,
                            items = own.items.filterNot { invite -> invite.code == code },
                            error = null,
                        )
                    }
                    onRevoked(code)
                }
                is CommunicationResult.Failed ->
                    state.update { it.copy(isRevoking = false, error = failureText(result.failure)) }
            }
        }
    }

    /** Загружает действующие коды; отказ — текст и «Повторить», прежние строки не стираются. */
    private fun load() {
        if (state.value.isLoading) return
        state.update { it.copy(isLoading = true, error = null) }
        scope.launch {
            when (val result = communication.invites()) {
                is CommunicationResult.Done ->
                    state.update { it.copy(isLoading = false, isLoaded = true, items = result.value) }
                is CommunicationResult.Failed ->
                    state.update { it.copy(isLoading = false, error = failureText(result.failure)) }
            }
        }
    }

    /** Текст отказа: «Нет связи» — своя подсказка, остальное — «Не удалось загрузить приглашения». */
    private fun failureText(failure: CommunicationFailure): UiText = when (failure) {
        CommunicationFailure.NETWORK -> UiText.Res(R.string.common_error_noInternet)
        else -> UiText.Res(R.string.invite_list_error)
    }
}
