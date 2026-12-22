/*
 * ChannelComments.kt
 * Inly Android · Общение · Каналы · Ветка комментариев
 *
 * Что делает: показывает ветку комментариев поста нижним листом: список комментариев и поле ввода всем участникам,
 * когда комментарии канала включены.
 * Зачем: C-0073 Ф5 (protocol/channels.md § «Посты и комментарии») — комментарии включены переключателем автора,
 * подписчик пишет комментарий в открытую ветку.
 * Связи: ChannelUiState.CommentsBranch; кит — InlyBottomSheet, InlyCard, InlyComposer, InlyHintText, InlyText;
 * показывает ChannelScreen.
 */

package chat.inly.messenger.features.communication.channels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.communication.InlyComposer
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyStatusKind
import chat.inly.messenger.designsystem.components.text.InlyStatusText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.presentation.ChatFormat
import kotlinx.collections.immutable.persistentListOf
import java.time.ZoneId

/** Разделитель частей подписи комментария. */
private const val COMMENT_SEPARATOR = " · "

/**
 * Ветка комментариев [branch]: список и поле ввода при [commentsEnabled], если пост не удалён;
 * [onSend] отправляет черновик.
 */
@Composable
internal fun ChannelCommentsSheet(
    branch: ChannelUiState.CommentsBranch,
    commentsEnabled: Boolean,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlyBottomSheet(
        title = stringResource(R.string.channels_comments_title),
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        if (branch.rows.isEmpty()) {
            InlyHintText(text = stringResource(R.string.channels_comments_empty))
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
            ) {
                items(branch.rows, key = { it.id }) { row -> CommentCard(row) }
            }
        }
        branch.error?.let { error ->
            InlyStatusText(
                text = error.resolve(),
                kind = InlyStatusKind.WARNING,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (branch.readOnly) {
            InlyHintText(text = stringResource(R.string.channels_post_deleted))
        } else if (commentsEnabled) {
            InlyComposer(
                text = branch.draft,
                onTextChange = onDraftChange,
                prompt = stringResource(R.string.channels_comment_placeholder),
                sendLabel = stringResource(R.string.channels_action_send),
                canSend = branch.draft.isNotBlank(),
                onSend = onSend,
            )
        } else {
            InlyHintText(text = stringResource(R.string.channels_comments_off))
        }
    }
}

/** Карточка комментария [row]: текст или заглушка и подпись автора со временем. */
@Composable
private fun CommentCard(row: ChannelUiState.Post) {
    InlyCard {
        when {
            row.deleted -> InlyHintText(text = stringResource(R.string.channels_post_deleted))
            row.locked -> InlyHintText(text = stringResource(R.string.channels_post_locked))
            else -> InlyText(text = row.text.orEmpty())
        }
        InlyHintText(text = commentMeta(row))
    }
}

/** Подпись комментария [row]: автор, время и «изменено». */
@Composable
private fun commentMeta(row: ChannelUiState.Post): String = buildList {
    // Автор комментария.
    add(row.author.resolve())
    // Время комментария на языке и в поясе телефона.
    add(ChatFormat.time(row.createdAt, LocalConfiguration.current.locales[0], ZoneId.systemDefault()))
    if (row.edited) add(stringResource(R.string.channels_post_edited))
}.joinToString(COMMENT_SEPARATOR)

@InlyPreviews
@Composable
private fun ChannelCommentsSheetPreview() {
    InlyTheme {
        ChannelCommentsSheet(
            branch = ChannelUiState.CommentsBranch(
                postId = "p1",
                rows = persistentListOf(
                    ChannelUiState.Post(
                        id = "c1",
                        num = 1,
                        text = "First comment",
                        author = chat.inly.messenger.core.l10n.UiText.Res(R.string.groups_member_unknown),
                        createdAt = 1_790_172_800,
                        edited = false,
                        pinned = false,
                        reactions = persistentListOf(),
                        myReaction = null,
                        commentCount = 0,
                        views = 1,
                        locked = false,
                        deleted = false,
                        mine = false,
                    ),
                ),
                draft = "",
            ),
            commentsEnabled = true,
            onDraftChange = {},
            onSend = {},
            onDismiss = {},
        )
    }
}
