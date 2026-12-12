/*
 * ChatGroupCallBanner.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: плашка под шапкой чата группы: «Идёт звонок · N» со значком звонка (или камеры у видеозвонка) и
 * кнопкой «Войти» — вход в идущий звонок группы (C-0071, ADR-078 п.7).
 * Зачем: звонок в группе начинается без звонка телефону, поэтому о нём узнают из чата; плашка нужна и глазам,
 * и TalkBack.
 * Связи: ChatUiState.GroupCallBanner, ChatHeaderActions.onJoinGroupCall; кит — InlyIconImage, InlyText,
 * InlyPrimaryButton. Аналог на iOS — плашка звонка в ContactChatView (C-0071 Ф6).
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatUiState

/**
 * Плашка идущего звонка группы: значок, «Идёт звонок · [banner]» и «Войти».
 *
 * Фон — цвет экрана без прозрачности: плашка стоит над лентой, и сквозь неё не должно быть видно пузырей (ERR-0114).
 */
@Composable
internal fun ChatGroupCallBanner(
    banner: ChatUiState.GroupCallBanner,
    onJoin: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(InlyTheme.colors.screenBackground)
            .padding(horizontal = InlySpacing.l, vertical = InlySpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyIconImage(
            icon = if (banner.video) InlyIcon.VIDEO else InlyIcon.CALL,
            contentDescription = null,
            tint = InlyTheme.colors.accent,
        )
        InlyText(
            text = stringResource(R.string.groupCall_bannerAndroid, banner.count),
            modifier = Modifier.weight(1f),
            style = InlyTheme.typography.subheadline,
            maxLines = 1,
        )
        InlyPrimaryButton(
            title = stringResource(R.string.groupCall_joinAndroid),
            onClick = { onJoin(banner.callId) },
            size = InlyButtonSize.COMPACT,
        )
    }
}

@InlyPreviews
@Composable
private fun ChatGroupCallBannerPreview() {
    InlyPreviewSurface {
        ChatGroupCallBanner(
            banner = ChatUiState.GroupCallBanner(callId = "call-1", count = 2, video = false),
            onJoin = {},
        )
        ChatGroupCallBanner(
            banner = ChatUiState.GroupCallBanner(callId = "call-2", count = 4, video = true),
            onJoin = {},
        )
    }
}
