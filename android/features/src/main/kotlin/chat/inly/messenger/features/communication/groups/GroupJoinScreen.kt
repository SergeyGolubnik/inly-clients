/*
 * GroupJoinScreen.kt
 * Inly Android · Общение · Группы · Экран вступления по ссылке
 *
 * Что делает: показывает название и число участников группы по ссылке, «Вступить» (или «Открыть чат», если я уже
 * участник), «Заявка отправлена, админ скоро ответит» после заявки и текст отказа для неверной ссылки.
 * Зачем: C-0051 Ф3 (ADR-028, ADR-071) — вступление по ссылке `https://inly.chat/g/<код>` в два касания; до нажатия
 * видно, куда вступаешь.
 * Связи: GroupJoinViewModel; кит — InlySheetScaffold, InlyCard, InlyText, InlyHintText, InlyPrimaryButton,
 * InlyStatusText; открывает AppRoot (маршрут GroupJoin). Аналог на iOS — GroupJoinScreen.swift.
 */

package chat.inly.messenger.features.communication.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyStatusKind
import chat.inly.messenger.designsystem.components.text.InlyStatusText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData

/**
 * Вступление в группу по ссылке: [onClose] закрывает экран, [onOpenChat] открывает чат группы по ключу чата.
 */
@Composable
public fun GroupJoinScreen(
    viewModel: GroupJoinViewModel,
    onClose: () -> Unit,
    onOpenChat: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Состояние вступления; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Вступил: открывается чат группы.
    LaunchedEffect(state.chatKey) {
        // Ключ чата группы, в которую я вступил; `null` — вступления не было.
        val chatKey = state.chatKey ?: return@LaunchedEffect
        viewModel.onChatOpened()
        onOpenChat(chatKey)
    }
    LifecycleStartEffect(viewModel) {
        viewModel.onAppear()
        onStopOrDispose { }
    }
    GroupJoinContent(
        state = state,
        onJoin = viewModel::onJoin,
        onOpenChannel = viewModel::onOpenChannel,
        onClose = onClose,
        modifier = modifier,
    )
}

/** Вступление по ссылке без ViewModel: состояние [state] и намерения экрана; превьюится отдельно. */
@Composable
private fun GroupJoinContent(
    state: GroupJoinUiState,
    onJoin: () -> Unit,
    onOpenChannel: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlySheetScaffold(
        title = stringResource(if (state.isChannel) R.string.channels_join_title else R.string.groups_join_title),
        closeTitle = stringResource(R.string.common_action_close),
        onClose = onClose,
        modifier = modifier,
    ) {
        if (state.pending) {
            InlyHintText(
                text = stringResource(
                    if (state.isChannel) R.string.channels_join_pending else R.string.groups_join_pending,
                ),
            )
            InlyPrimaryButton(
                title = stringResource(R.string.common_action_close),
                onClick = onClose,
            )
        } else {
            GroupPreview(state = state)
            state.error?.let { error -> InlyStatusText(text = error.resolve(), kind = InlyStatusKind.WARNING) }
            JoinAction(
                state = state,
                onJoin = onJoin,
                onOpenChannel = onOpenChannel,
                onClose = onClose,
            )
        }
    }
}

/** Превью группы: название и число участников, пока ссылка читается — «Загрузка…». */
@Composable
private fun GroupPreview(state: GroupJoinUiState) {
    // Название группы по ссылке; `null` — превью ещё не загрузилось или ссылка неверна.
    val title = state.title
    when {
        state.isLoading -> InlyHintText(text = stringResource(R.string.groups_join_loading))
        title != null -> InlyCard {
            Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
                InlyText(text = title, style = InlyTheme.typography.headline)
                InlyHintText(text = state.countText.resolve())
                if (state.isChannel) {
                    when {
                        state.isMember -> InlyHintText(text = stringResource(R.string.channels_already_subscribed))
                        state.joinApproval ->
                            InlyHintText(text = stringResource(R.string.channels_join_approval_note))
                    }
                }
            }
        }
    }
}

/** Кнопка вступления: «Открыть чат» для участника, иначе «Вступить»; без превью ссылки кнопки нет. */
@Composable
private fun JoinAction(
    state: GroupJoinUiState,
    onJoin: () -> Unit,
    onOpenChannel: () -> Unit,
    onClose: () -> Unit,
) {
    if (state.title == null) return
    if (state.isMember) {
        InlyPrimaryButton(
            title = stringResource(if (state.isChannel) R.string.channels_open else R.string.groups_join_open),
            onClick = if (state.isChannel) onOpenChannel else onClose,
        )
    } else {
        // Подпись кнопки: у канала — заявка на подписку при одобрении или «Подписаться».
        val joinTitle = when {
            !state.isChannel -> R.string.groups_join_join
            state.joinApproval -> R.string.channels_join_request
            else -> R.string.channels_subscribe
        }
        InlyPrimaryButton(
            title = stringResource(joinTitle),
            onClick = onJoin,
            enabled = !state.isLoading,
        )
    }
}

@InlyPreviews
@Composable
private fun GroupJoinScreenPreview() {
    InlyTheme {
        GroupJoinScreen(
            viewModel = viewModel { CommunicationPreviewData.groupJoinViewModel() },
            onClose = {},
            onOpenChat = {},
        )
    }
}

@InlyPreviews
@Composable
private fun GroupJoinPendingPreview() {
    InlyTheme {
        GroupJoinContent(
            state = GroupJoinUiState(isLoading = false, pending = true),
            onJoin = {},
            onOpenChannel = {},
            onClose = {},
        )
    }
}
