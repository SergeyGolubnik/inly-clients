/*
 * InlyChatTopBar.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: шапка чата: «назад», аватар, имя с подписью («печатает…», «в сети», «был(а) …») и кнопки справа;
 * касание имени открывает карточку собеседника.
 * Зачем: одна шапка у чата и у будущих чатов с другими собеседниками; подпись меняется на месте и не двигает имя.
 * Связи: InlyIconButton, InlyText; рисует экран чата. Аналог на iOS — навигационная панель ContactChatView.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.content.InlyAvatar
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.models.communication.AvatarPhoto

/**
 * [wrapTitle] даёт имени больше места при крупном шрифте в простом режиме.
 * Шапка чата. [onBack] — «назад» с подписью [backLabel], [onTitleClick] — к карточке; [actions] — кнопки справа.
 */
@Composable
public fun InlyChatTopBar(
    title: String,
    initials: String,
    backLabel: String,
    onBack: () -> Unit,
    onTitleClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    photo: AvatarPhoto? = null,
    wrapTitle: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.formRow)
            .padding(horizontal = InlySpacing.xxs),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyIconButton(icon = InlyIcon.ARROW_LEFT, contentDescription = backLabel, onClick = onBack)
        Row(
            modifier = Modifier.weight(1f).clickable(role = Role.Button, onClick = onTitleClick),
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // При увеличенном шрифте отдаём ширину аватара имени вместо нескольких букв с многоточием.
            if (!wrapTitle || LocalDensity.current.fontScale <= 1f) InlyAvatar(initials = initials, photo = photo)
            Column {
                InlyText(
                    text = title,
                    style = InlyTheme.typography.headline,
                    maxLines = if (wrapTitle) WRAPPED_TITLE_LINES else 1,
                )
                if (subtitle != null) {
                    InlyText(
                        text = subtitle,
                        style = InlyTheme.typography.caption,
                        color = InlyTheme.colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        actions()
    }
}

/** Оставляем место и для переписки, когда имя или название группы занимают много строк. */
private const val WRAPPED_TITLE_LINES = 3

@InlyPreviews
@Composable
private fun InlyChatTopBarPreview() {
    InlyPreviewSurface {
        InlyChatTopBar(
            title = stringResource(R.string.demo_chat_peerLine1),
            initials = stringResource(R.string.chat_you).take(1),
            backLabel = stringResource(R.string.common_action_done),
            onBack = {},
            onTitleClick = {},
            subtitle = stringResource(R.string.chat_header_typing),
            actions = {
                InlyIconButton(
                    icon = InlyIcon.CALL,
                    contentDescription = stringResource(R.string.communication_chat_callLabel),
                    onClick = {},
                )
            },
        )
    }
}
