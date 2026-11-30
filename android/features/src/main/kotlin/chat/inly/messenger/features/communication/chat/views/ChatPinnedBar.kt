/*
 * ChatPinnedBar.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: плашка закреплённых сообщений под шапкой и лист «Закреплённые сообщения». Плашка показывает текущий
 * закреп; касание ведёт к нему и переключает плашку на следующий (более старый, по кругу), как в Telegram.
 * Закрепов несколько — справа «Все закреплённые»: лист со списком (касание — к сообщению, крестик — открепить)
 * и «Открепить все».
 * Зачем: несколько закрепов у пары (C-0056, ADR-061). Номер текущего закрепа — состояние вида, не ViewModel:
 * он нужен только плашке и сбрасывается вместе с экраном.
 * Связи: ChatUiState.pinned, ChatHeaderActions; кит — InlyPinnedMessageBar, InlyBottomSheet.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyDestructiveButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.communication.InlyPinnedMessageBar
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatUiState
import kotlinx.collections.immutable.ImmutableList

/** Наибольшая высота списка в листе: дальше список прокручивается, «Открепить все» остаётся видно. */
private val LIST_MAX_HEIGHT = 420.dp

/** Плашка закреплённых [pinned] (самые новые первыми) и лист «Все закреплённые». */
@Composable
internal fun ChatPinnedBar(pinned: ImmutableList<ChatUiState.Pinned>, actions: ChatHeaderActions) {
    // Номер закрепа на плашке; список стал короче — номер внутри него.
    var index by rememberSaveable { mutableIntStateOf(0) }
    val current = index.coerceIn(0, pinned.lastIndex)
    // Открыт лист «Все закреплённые».
    var listOpen by rememberSaveable { mutableStateOf(false) }
    // Текущий закреп.
    val item = pinned[current]
    InlyPinnedMessageBar(
        title = if (pinned.size > 1) {
            stringResource(R.string.chat_pinned_title_position, current + 1, pinned.size)
        } else {
            stringResource(R.string.chat_pinned_title)
        },
        text = item.text.resolve(),
        unpinLabel = stringResource(R.string.chat_list_unpin),
        onClick = {
            actions.onShowPinned(item.id)
            index = (current + 1) % pinned.size
        },
        onUnpin = { actions.onUnpin(item.id) },
        count = pinned.size,
        position = current,
        allLabel = stringResource(R.string.chat_pinned_all),
        onShowAll = { listOpen = true },
    )
    if (listOpen && pinned.size > 1) {
        PinnedListSheet(
            pinned = pinned,
            actions = actions,
            onShow = { position ->
                listOpen = false
                actions.onShowPinned(pinned[position].id)
                index = (position + 1) % pinned.size
            },
            onDismiss = { listOpen = false },
        )
    }
}

/** Лист «Закреплённые сообщения»: строки закрепов и «Открепить все». */
@Composable
private fun PinnedListSheet(
    pinned: ImmutableList<ChatUiState.Pinned>,
    actions: ChatHeaderActions,
    onShow: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    InlyBottomSheet(title = stringResource(R.string.chat_pinned_list_title), onDismiss = onDismiss) {
        Column(modifier = Modifier.heightIn(max = LIST_MAX_HEIGHT).verticalScroll(rememberScrollState())) {
            pinned.forEachIndexed { position, item ->
                PinnedRow(item, onClick = { onShow(position) }, onUnpin = { actions.onUnpin(item.id) })
            }
        }
        InlyDestructiveButton(
            title = stringResource(R.string.chat_pinned_unpin_all),
            onClick = {
                onDismiss()
                actions.onUnpinAll()
            },
            modifier = Modifier.fillMaxWidth(),
            size = InlyButtonSize.WIDE,
        )
    }
}

/** Строка закрепа: булавка, начало текста, крестик «Открепить». */
@Composable
private fun PinnedRow(item: ChatUiState.Pinned, onClick: () -> Unit, onUnpin: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = InlySpacing.s),
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InlyIconImage(InlyIcon.PIN, contentDescription = null, tint = InlyTheme.colors.accent)
            InlyText(text = item.text.resolve(), maxLines = 2)
        }
        InlyIconButton(
            icon = InlyIcon.CLOSE,
            contentDescription = stringResource(R.string.chat_list_unpin),
            onClick = onUnpin,
            style = InlyIconButtonStyle.MUTED,
        )
    }
}
