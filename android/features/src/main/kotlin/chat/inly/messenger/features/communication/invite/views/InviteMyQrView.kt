/*
 * InviteMyQrView.kt
 * Inly Android · Общение · Приглашение · Вид
 *
 * Что делает: вкладка «Мой QR»: аватар и имя, QR-код ссылки `https://inly.chat/c/<код>`, код «XXXX-XXXX», подсказка,
 * «Поделиться ссылкой», «Мои приглашения» (список действующих кодов) и предупреждение про уведомления.
 * Зачем: приглашающий показывает QR или отправляет ссылку; собеседнику приложение не нужно устанавливать заранее —
 * ссылка откроет страницу (iOS 2.0).
 * Связи: рисует InviteScreen; QR и аватар — InlyQrCode, InlyAvatar (кит); данные — InviteUiState.
 */

package chat.inly.messenger.features.communication.invite.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyAvatar
import chat.inly.messenger.designsystem.components.content.InlyInlineBanner
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.content.InlyQrCode
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.invite.InviteUiState
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData

/**
 * «Мой QR». [onShare] — «Поделиться ссылкой» (текст берёт экран из [InviteUiState.shareText]); [onOpenInvites] —
 * «Мои приглашения» (список действующих кодов); [onAllowNotifications] — «Включить уведомления» под предупреждением.
 */
@Composable
internal fun InviteMyQrView(
    state: InviteUiState,
    onShare: () -> Unit,
    onOpenInvites: () -> Unit,
    onAllowNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.l)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
        ) {
            // Кто приглашает: фото и имя — как увидит собеседник.
            InlyAvatar(initials = state.initials, photo = state.photo, size = InlySize.avatarLarge)
            if (state.name.isNotBlank()) InlyText(text = state.name, style = InlyTheme.typography.headline)
            if (state.inviteUrl != null) {
                InlyQrCode(text = state.inviteUrl, contentDescription = stringResource(R.string.invite_myQR_label))
                state.displayCode?.let { code ->
                    InlyText(
                        text = stringResource(R.string.invite_myQR_code, code),
                        style = InlyTheme.typography.headline,
                    )
                }
            } else {
                InlyProgressIndicator()
                InlyHintText(text = stringResource(R.string.invite_myQR_loading), textAlign = TextAlign.Center)
            }
            InlyHintText(text = stringResource(R.string.invite_myQR_hint), textAlign = TextAlign.Center)
        }
        InlyPrimaryButton(
            title = stringResource(R.string.invite_shareLink),
            onClick = onShare,
            icon = InlyIcon.SHARE,
            size = InlyButtonSize.WIDE,
            enabled = state.shareText != null,
        )
        InlyQuietButton(
            title = stringResource(R.string.invite_list_button),
            onClick = onOpenInvites,
            fullWidth = true,
        )
        if (state.notificationsOff) {
            InlyInlineBanner(
                icon = InlyIcon.NOTIFICATIONS,
                message = stringResource(R.string.communication_readiness_unreachable),
                actionTitle = stringResource(R.string.settings_notifications_enable),
                onClick = onAllowNotifications,
            )
        }
        InlyHintText(text = stringResource(R.string.invite_tiedToPhone))
    }
}

@InlyPreviews
@Composable
private fun InviteMyQrViewPreview() {
    InlyPreviewSurface {
        InviteMyQrView(
            state = CommunicationPreviewData.invite,
            onShare = {},
            onOpenInvites = {},
            onAllowNotifications = {},
        )
    }
}

@InlyPreviews
@Composable
private fun InviteMyQrViewLoadingPreview() {
    InlyPreviewSurface {
        InviteMyQrView(
            state = CommunicationPreviewData.invite.copy(inviteUrl = null, displayCode = null, shareText = null),
            onShare = {},
            onOpenInvites = {},
            onAllowNotifications = {},
        )
    }
}
