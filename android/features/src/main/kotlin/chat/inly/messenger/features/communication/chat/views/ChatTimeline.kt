/*
 * ChatTimeline.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лента чата: список снизу вверх (новые внизу), разделители дней, «Новые сообщения», пузыри; сама
 * прокручивается к сообщению, которое попросили показать, и вниз при новом своём сообщении; сервисную строку таймера
 * исчезающих (C-0068) рисует разделителем дня.
 * Зачем: общее место показа сообщений; пустой чат показывает подсказку.
 * Связи: ChatUiState, ChatBubbleItem; кит — InlyDaySeparator.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.communication.InlyDaySeparator
import chat.inly.messenger.designsystem.components.communication.InlyEventBubble
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatGeo
import chat.inly.messenger.features.communication.chat.ChatPolls
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.preview.ChatPreviewData
import chat.inly.messenger.services.stickers.StickerStore
import java.io.File

/**
 * Лента чата.
 *
 * @param state состояние чата: строки, проигрывание, просьба прокрутить.
 * @param actions действия над сообщениями.
 * @param fileOf файл вложения по имени.
 * @param onScrollHandled просьба прокрутить выполнена.
 * @param polls действия опросов (C-0070).
 * @param stickerStore хранилище картинок стикеров (C-0072).
 * @param geo действия геопозиции (C-0118).
 */
@Composable
internal fun ChatTimeline(
    state: ChatUiState,
    actions: ChatMessageActions,
    fileOf: (String) -> File?,
    onScrollHandled: () -> Unit,
    modifier: Modifier = Modifier,
    polls: ChatPolls.Intents = ChatPolls.Intents(),
    stickerStore: StickerStore? = null,
    geo: ChatGeo.Intents = ChatGeo.Intents(),
) {
    // Строки снизу вверх: у ленты `reverseLayout` новое сообщение — первый элемент.
    val reversed = state.entries.asReversed()
    val list = rememberLazyListState()
    // Прокрутка к просимому сообщению и вниз при новом сообщении.
    LaunchedEffect(state.scrollRequest) {
        // Строка ленты (уже `m-<id>`, ChatSearch), к которой прокрутить, и её место (ERR-0059).
        val target = state.scrollRequest ?: return@LaunchedEffect
        val index = reversed.indexOfFirst { it.id == target }
        if (index >= 0) list.animateScrollToItem(index)
        onScrollHandled()
    }
    // Прежняя нижняя строка: новое сообщение дня приходит вместе с плашкой даты, сверху встают
    // две строки, и лента, держа якорь, сдвигается дальше чем на одну (C-0070).
    val lastTop = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reversed.firstOrNull()?.id) {
        val added = reversed.indexOfFirst { it.id == lastTop.value }.coerceAtLeast(0)
        lastTop.value = reversed.firstOrNull()?.id
        if (list.firstVisibleItemIndex <= 1 + added) list.animateScrollToItem(0)
    }
    Box(modifier = modifier.fillMaxSize()) {
        if (reversed.isEmpty()) {
            EmptyHint(state.emptyText.resolve(), Modifier.align(Alignment.Center))
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = list,
            reverseLayout = true,
            contentPadding = PaddingValues(horizontal = InlySpacing.s, vertical = InlySpacing.s),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
        ) {
            items(reversed, key = { it.id }) { entry ->
                when (entry) {
                    is ChatEntry.Day -> InlyDaySeparator(title = entry.title.resolve())
                    is ChatEntry.Service -> InlyDaySeparator(title = entry.text.resolve())
                    ChatEntry.NewMessages ->
                        InlyDaySeparator(title = stringResource(R.string.chat_newMessages), highlighted = true)
                    is ChatEntry.Call -> InlyEventBubble(
                        icon = if (entry.isMissed) InlyIcon.CALL_END else InlyIcon.CALL,
                        title = entry.title.resolve(),
                        detail = entry.detail.resolve(),
                        isMine = entry.isMine,
                        showsTail = entry.showsTail,
                    )
                    is ChatEntry.Message -> ChatBubbleItem(
                        row = entry.row,
                        playback = state.playback,
                        fileOf = fileOf,
                        actions = actions,
                        polls = polls,
                        stickerStore = stickerStore,
                        geo = geo,
                        isSharing = state.geo.isRunning(entry.row.id),
                    )
                }
            }
        }
    }
}

@InlyPreviews
@Composable
private fun ChatTimelinePreview() {
    InlyPreviewSurface {
        ChatTimeline(
            state = ChatPreviewData.state,
            actions = ChatMessageActions(),
            fileOf = { null },
            onScrollHandled = {},
        )
    }
}

/** Подсказка пустой ленты на плашке: на узоре она терялась (C-0126). */
@Composable
private fun EmptyHint(text: String, modifier: Modifier) {
    InlyHintText(
        text = text,
        modifier = modifier
            .padding(InlySpacing.xxl)
            .background(InlyTheme.colors.surfaceCard, InlyRadius.bannerShape)
            .padding(InlySpacing.m),
        textAlign = TextAlign.Center,
    )
}
