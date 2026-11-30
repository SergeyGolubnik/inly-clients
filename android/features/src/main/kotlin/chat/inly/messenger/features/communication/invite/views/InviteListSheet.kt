/*
 * InviteListSheet.kt
 * Inly Android · Общение · Приглашение · Вид
 *
 * Что делает: лист «Мои приглашения»: строки действующих кодов (код крупно, имя пригласившего, «Действует до …») с
 * кнопкой «Отозвать», вопрос «Отозвать приглашение?», пустое состояние и ошибка с «Повторить».
 * Зачем: старый код живёт до истечения срока, и человек должен видеть все свои живые коды и уметь отозвать лишний, не
 * теряя «Мой QR» (iOS 2.0, «Мои приглашения»).
 * Связи: рисует InviteScreen в отдельном окне; данные — InviteListUiState; кит — InlySheetScaffold, InlyCard,
 * InlyQuietButton, InlyConfirmDialog.
 */

package chat.inly.messenger.features.communication.invite.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.invite.InviteListUiState
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData
import chat.inly.messenger.models.communication.ActiveInvite
import java.text.DateFormat
import java.util.Date

/**
 * «Мои приглашения» без ViewModel: состояние [state] и лямбды намерений. [onRevoke] — «Отозвать» у строки,
 * [onConfirmRevoke] и [onDismissConfirm] — ответ на «Отозвать приглашение?», [onRetry] — повторная загрузка,
 * [onClose] — закрыть лист.
 */
@Composable
internal fun InviteListSheet(
    state: InviteListUiState,
    onRevoke: (String) -> Unit,
    onConfirmRevoke: () -> Unit,
    onDismissConfirm: () -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlySheetScaffold(
        title = stringResource(R.string.invite_list_title),
        modifier = modifier,
        closeTitle = stringResource(R.string.common_action_done),
        onClose = onClose,
    ) {
        if (state.isLoading && state.items.isEmpty()) InlyProgressIndicator()
        state.error?.let { failure ->
            InlyCard {
                Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
                    InlyHintText(text = failure.resolve())
                    InlyQuietButton(
                        title = stringResource(R.string.communication_action_retry),
                        onClick = onRetry,
                    )
                }
            }
        }
        if (state.isLoaded && state.items.isEmpty()) {
            InlyHintText(text = stringResource(R.string.invite_list_empty))
        }
        if (state.items.isNotEmpty()) {
            InlyCard {
                Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
                    state.items.forEach { invite ->
                        InviteRow(invite = invite, enabled = !state.isRevoking, onRevoke = onRevoke)
                    }
                }
            }
        }
    }
    if (state.confirmRevoke != null) {
        InlyConfirmDialog(
            title = stringResource(R.string.invite_list_revokeTitle),
            message = stringResource(R.string.invite_list_revokeMessage),
            confirmTitle = stringResource(R.string.invite_list_revoke),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = onConfirmRevoke,
            onDismiss = onDismissConfirm,
            destructive = true,
        )
    }
}

/** Строка приглашения: код крупно, имя пригласившего, срок действия и «Отозвать». */
@Composable
private fun InviteRow(invite: ActiveInvite, enabled: Boolean, onRevoke: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
            InlyText(text = invite.displayCode, style = InlyTheme.typography.headline)
            invite.label?.let { label ->
                InlyText(text = label, style = InlyTheme.typography.callout)
            }
            InlyHintText(
                text = if (invite.reusable) {
                    stringResource(R.string.invite_list_personal)
                } else {
                    stringResource(R.string.invite_list_expires, expiresAt(invite.expiresAt))
                },
            )
        }
        InlyQuietButton(
            title = stringResource(R.string.invite_list_revoke),
            onClick = { onRevoke(invite.code) },
            enabled = enabled,
        )
    }
}

/** Срок действия [epochSeconds] коротким форматом языка телефона: «17.11.2026, 14:05». */
private fun expiresAt(epochSeconds: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(epochSeconds * MILLIS_PER_SECOND))

/** Миллисекунд в секунде: сервер отдаёт время в секундах Unix. */
private const val MILLIS_PER_SECOND = 1_000L

@InlyPreviews
@Composable
private fun InviteListSheetPreview() {
    InlyPreviewSurface {
        InviteListSheet(
            state = CommunicationPreviewData.inviteList,
            onRevoke = {},
            onConfirmRevoke = {},
            onDismissConfirm = {},
            onRetry = {},
            onClose = {},
        )
    }
}

@InlyPreviews
@Composable
private fun InviteListSheetEmptyPreview() {
    InlyPreviewSurface {
        InviteListSheet(
            state = CommunicationPreviewData.inviteList.copy(items = emptyList()),
            onRevoke = {},
            onConfirmRevoke = {},
            onDismissConfirm = {},
            onRetry = {},
            onClose = {},
        )
    }
}

@InlyPreviews
@Composable
private fun InviteListSheetErrorPreview() {
    InlyPreviewSurface {
        InviteListSheet(
            state = CommunicationPreviewData.inviteList.copy(
                items = emptyList(),
                error = UiText.Res(R.string.invite_list_error),
            ),
            onRevoke = {},
            onConfirmRevoke = {},
            onDismissConfirm = {},
            onRetry = {},
            onClose = {},
        )
    }
}

@InlyPreviews
@Composable
private fun InviteListSheetRevokePreview() {
    InlyPreviewSurface {
        InviteListSheet(
            state = CommunicationPreviewData.inviteList.copy(confirmRevoke = "M4TQ8ZKD"),
            onRevoke = {},
            onConfirmRevoke = {},
            onDismissConfirm = {},
            onRetry = {},
            onClose = {},
        )
    }
}
