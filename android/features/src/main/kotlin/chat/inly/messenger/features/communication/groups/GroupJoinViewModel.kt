/*
 * GroupJoinViewModel.kt
 * Inly Android · Общение · Группы · ViewModel вступления по ссылке
 *
 * Что делает: показывает превью ссылки группы (название, участники), вступает по коду — сразу или заявкой на
 * одобрение — и отдаёт ключ чата группы.
 * Зачем: C-0051 Ф3 (ADR-028, ADR-071) — ссылка `https://inly.chat/g/<код>` ведёт в группу; неверная или отозванная
 * ссылка объясняется словами, а не кодом ошибки.
 * Связи: GroupsService (:services); показывает GroupJoinScreen; тексты — GroupDisplay. Аналог на iOS —
 * GroupJoinViewModel.swift.
 */

package chat.inly.messenger.features.communication.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.services.groups.GroupJoin
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.groups.GroupsService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel вступления по ссылке.
 *
 * @property code код ссылки группы (из аргументов маршрута).
 * @property groups группы: превью ссылки и вступление.
 */
public class GroupJoinViewModel(
    public val code: String,
    private val groups: GroupsService,
) : ViewModel() {
    /** Состояние вступления. */
    private val state = MutableStateFlow(GroupJoinUiState())

    /** Состояние экрана вступления. */
    public val uiState: StateFlow<GroupJoinUiState> = state.asStateFlow()

    /** Экран открылся: превью ссылки читается с сервера. */
    public fun onAppear() {
        state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = groups.preview(code)) {
                is GroupResult.Done -> state.update {
                    it.copy(
                        isLoading = false,
                        title = result.value.title,
                        groupId = result.value.groupId,
                        memberCount = result.value.memberCount,
                        isChannel = result.value.kind == GroupKind.CHANNEL,
                        joinApproval = result.value.joinApproval,
                        isMember = result.value.member,
                    )
                }

                is GroupResult.Failed -> state.update {
                    it.copy(
                        isLoading = false,
                        title = null,
                        groupId = null,
                        isChannel = false,
                        joinApproval = false,
                        error = result.failure.text(),
                    )
                }
            }
        }
    }

    /** «Вступить»: группа открывается сразу или заявка ждёт одобрения админа. */
    public fun onJoin() {
        if (state.value.title == null) return
        state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = groups.join(code)) {
                is GroupResult.Done -> when (val join = result.value) {
                    is GroupJoin.Joined -> state.update {
                        it.copy(isLoading = false, chatKey = GroupChat.key(join.groupId))
                    }

                    is GroupJoin.Pending -> state.update { it.copy(isLoading = false, pending = true) }
                }

                is GroupResult.Failed -> state.update {
                    it.copy(isLoading = false, error = result.failure.text())
                }
            }
        }
    }

    /** «Открыть канал» для уже подписанного: переход в чат без повторного POST подписки. */
    public fun onOpenChannel() {
        // Идентификатор канала из превью ссылки.
        val groupId = state.value.groupId ?: return
        state.update { it.copy(chatKey = GroupChat.key(groupId)) }
    }

    /** Чат группы открыт: повторно его не открывать. */
    public fun onChatOpened() {
        state.update { it.copy(chatKey = null) }
    }
}
