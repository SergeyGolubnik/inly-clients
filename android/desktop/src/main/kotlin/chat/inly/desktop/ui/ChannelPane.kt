/*
 * ChannelPane.kt
 * Inly · Десктоп · Каналы · Справа
 *
 * Что делает: правая панель канала (C-0073 Ф7, ADR-080 п.8): шапка с названием и числом подписчиков, плашка
 * «Ждём ключ от автора канала», ошибка операции, лента постов снизу вверх (автор или название канала, время,
 * «изменено», «закреплено», текст, фото или имя файла, счётчики реакций и комментариев, «Ждём ключ», «Пост удалён»),
 * меню поста у автора («Закрепить/Открепить», «Удалить» с подтверждением), поле ввода и скрепка только у автора;
 * подписчику — строка «Писать в канал может только автор».
 * Зачем: десктоп читает ленту канала как устройство подписчика и пишет, если учётная запись — автор (владелец/админ);
 * права меню — по protocol/channels.md: закреп только owner/admin, удаление — автор поста или owner/admin.
 * Связи: панель без состояния — посты, роли, ошибка, фото и колбэки приходят из DesktopApp (DesktopAppState);
 * образец вёрстки — ChatPane, образец действий — Android ChannelScreen/ChannelViewModel; строки — DesktopStrings.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyPattern
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.services.channels.ChannelAttachment
import chat.inly.messenger.services.channels.ChannelPost
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Наибольшая ширина фото поста канала, dp (ТЗ H-0112). */
private val CHANNEL_PHOTO_WIDTH = 420.dp

/** Стандартный набор реакций канала — как на Android (`ChannelScreen.REACTION_EMOJIS`). */
private val CHANNEL_REACTION_EMOJIS = listOf("👍", "❤️", "😂", "😮", "😢", "🔥")

/** Наибольшее число строк поля ввода поста до прокрутки внутри него. */
private const val MAX_INPUT_LINES = 6

/** Доля высоты/ширины фото в допустимых пределах: лента не «прыгает» от очень высокого или широкого кадра. */
private const val MIN_PHOTO_RATIO = 0.5f
private const val MAX_PHOTO_RATIO = 2.5f

/** Счётчик реакции поста: эмодзи, число и моя ли это реакция. */
internal data class ChannelReaction(val emoji: String, val count: Int, val mine: Boolean)

/** Корневые посты канала по возрастанию `num`: комментарии (с `parent_id`) в ленту не попадают. */
internal fun channelRootPosts(posts: List<ChannelPost>): List<ChannelPost> =
    posts.filter { post -> post.parentId == null }.sortedBy { post -> post.num }

/** Подпись поста: имя автора, иначе название канала, иначе «Автор». */
internal fun channelAuthorName(post: ChannelPost, channelTitle: String): String =
    post.authorName?.takeIf { it.isNotBlank() }
        ?: channelTitle.takeIf { it.isNotBlank() }
        ?: DesktopStrings.channelAuthorUnknown

/** Счётчики реакций поста по убыванию; моя реакция отмечается по `myReaction`, а не по числу. */
internal fun channelReactions(post: ChannelPost): List<ChannelReaction> {
    val counts = post.reactions.filterValues { count -> count > 0 }.map { (emoji, count) ->
        ChannelReaction(emoji, count, emoji == post.myReaction)
    }.sortedWith(compareByDescending<ChannelReaction> { reaction -> reaction.count }.thenBy { reaction -> reaction.emoji })
    val mine = post.myReaction
    return if (mine != null && counts.none { reaction -> reaction.emoji == mine }) {
        counts + ChannelReaction(mine, 1, true)
    } else {
        counts
    }
}

/** Удалить пост можно по протоколу: автор поста или owner/admin; удалённый не удаляется повторно. */
internal fun canDeleteChannelPost(canManage: Boolean, post: ChannelPost): Boolean =
    !post.deleted && (canManage || post.mine)

/** Закрепить/открепить пост может только owner/admin (автор канала), и только живой пост. */
internal fun canPinChannelPost(canManage: Boolean, post: ChannelPost): Boolean =
    canManage && !post.deleted && post.parentId == null

/** У поста есть меню действий: закреп у автора канала или удаление у автора поста / автора канала. */
internal fun hasChannelPostMenu(canManage: Boolean, post: ChannelPost): Boolean =
    canDeleteChannelPost(canManage, post) || canPinChannelPost(canManage, post)

/**
 * Правая панель канала. [title] — название, [subscriberCount] — подписчиков, [posts] — посты канала (комментарии
 * отфильтровываются), [canManage] — я владелец/админ (автор канала), [commentsEnabled] — комментарии включены,
 * [waitingKey] — нет ключа текущей эпохи, [error] — ошибка операции коротким текстом, [channelId] — id канала
 * (привязка колбэков и черновика), [loadPhoto] — ленивая загрузка фото по id вложения при создании элемента ленты.
 * Колбэки: [onSendPost] — текст поста (true — ушло, иначе черновик остаётся), [onSendFile] — путь файла и подпись,
 * [onReact] — эмодзи на посте, [onDeletePost] — удаление после подтверждения, [onPinPost] — закрепить/открепить,
 * [onPostsShown] — лента канала показана до `num`.
 */
@Composable
fun ChannelPane(
    title: String,
    subscriberCount: Int,
    posts: List<ChannelPost>,
    canManage: Boolean,
    waitingKey: Boolean,
    error: String?,
    commentsEnabled: Boolean = true,
    channelId: String = title,
    loadPhoto: suspend (String) -> ImageBitmap? = { null },
    onSendPost: suspend (String, String) -> Boolean = { _, _ -> true },
    onSendFile: suspend (String, String, String) -> Boolean = { _, _, _ -> true },
    onReact: (String, String, String) -> Unit = { _, _, _ -> },
    onDeletePost: (String, String) -> Unit = { _, _ -> },
    onPinPost: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onPostsShown: (String, Long) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Корутины отправки постов живут, пока панель в композиции.
    val scope = rememberCoroutineScope()
    // Лента: только корневые посты по порядку номеров.
    val roots = remember(posts) { channelRootPosts(posts) }
    // Последний номер показанного поста: отметка прочитанного идёт с id канала, откуда посты.
    val lastNum = roots.lastOrNull()?.num
    LaunchedEffect(channelId, lastNum) {
        if (lastNum != null) onPostsShown(channelId, lastNum)
    }
    // Положение ленты: новое — внизу, лента уходит к нему.
    val listState = rememberLazyListState()
    LaunchedEffect(roots.size) {
        if (roots.isNotEmpty()) listState.animateScrollToItem(roots.lastIndex)
    }
    // Черновик, подтверждение удаления и отправка свои у канала: смена канала их сбрасывает.
    var draft by remember(channelId) { mutableStateOf("") }
    var pendingDelete by remember(channelId) { mutableStateOf<String?>(null) }
    var sending by remember(channelId) { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxSize().desktopBackdrop(InlyPattern.CHAT)) {
        ChannelHeader(title = title, subscriberCount = subscriberCount)
        HorizontalDivider(thickness = InlySize.hairline, color = colors.surfaceCardStroke)
        if (waitingKey) ChannelWaitingStrip()
        if (error != null) ChannelErrorStrip(error)
        ChannelFeed(
            roots = roots,
            title = title,
            commentsEnabled = commentsEnabled,
            canManage = canManage,
            loadPhoto = loadPhoto,
            listState = listState,
            onReact = { postId, emoji -> onReact(channelId, postId, emoji) },
            onPinPost = { postId, pinned -> onPinPost(channelId, postId, pinned) },
            onDeleteRequest = { postId -> pendingDelete = postId },
            modifier = Modifier.weight(1f),
        )
        pendingDelete?.let { postId ->
            ChannelDeleteConfirmStrip(
                onConfirm = {
                    pendingDelete = null
                    onDeletePost(channelId, postId)
                },
                onCancel = { pendingDelete = null },
            )
        }
        if (canManage) {
            ChannelInput(
                draft = draft,
                onDraftChange = { text -> draft = text },
                onSend = {
                    val text = draft.trim()
                    if (text.isNotEmpty() && !sending) {
                        sending = true
                        scope.launch {
                            val sent = onSendPost(channelId, text)
                            sending = false
                            if (sent && draft == text) draft = ""
                        }
                    }
                },
                onPickFile = { path ->
                    val caption = draft
                    if (!sending) {
                        sending = true
                        scope.launch {
                            val sent = onSendFile(channelId, path, caption)
                            sending = false
                            if (sent && draft == caption) draft = ""
                        }
                    }
                },
            )
        } else {
            ChannelNoWriteBar()
        }
    }
}

/** Шапка канала: аватарка-буквы, название (при пустом — «Канал») и «N подписчиков». */
@Composable
private fun ChannelHeader(title: String, subscriberCount: Int) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Название канала: пустое имя показывается как «Канал».
    val shown = title.ifBlank { DesktopStrings.channelFallback }
    Row(
        modifier = Modifier.fillMaxWidth().background(colors.screenBackground)
                .heightIn(min = InlySize.markHeader + InlySpacing.s)
            .padding(start = InlySpacing.l, end = InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        DesktopAvatar(name = shown, photo = null, size = InlySize.roundButton)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
            Text(
                text = shown,
                style = InlyDesktop.typography.style(InlyTextStyle.HEADLINE),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = DesktopStrings.subscribers(subscriberCount),
                style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Плашка «Ждём ключ от автора канала» под шапкой. */
@Composable
private fun ChannelWaitingStrip() {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Text(
        text = DesktopStrings.channelWaitingKey,
        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
        color = colors.textPrimary,
        modifier = Modifier.fillMaxWidth()
            .background(colors.warning.copy(alpha = InlyOpacity.bannerFill))
            .padding(horizontal = InlySpacing.l, vertical = InlySpacing.xs),
    )
}

/** Короткая ошибка операции канала под шапкой. */
@Composable
private fun ChannelErrorStrip(text: String) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Text(
        text = text,
        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
        color = colors.error,
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = InlySpacing.l, vertical = InlySpacing.xs),
    )
}

/** Лента постов канала: новое внизу, по центру читаемой колонки; пусто — подсказка. */
@Composable
private fun ChannelFeed(
    roots: List<ChannelPost>,
    title: String,
    commentsEnabled: Boolean,
    canManage: Boolean,
    loadPhoto: suspend (String) -> ImageBitmap?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onReact: (String, String) -> Unit,
    onPinPost: (String, Boolean) -> Unit,
    onDeleteRequest: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        if (roots.isEmpty()) {
            Text(
                text = DesktopStrings.channelEmpty,
                style = InlyDesktop.typography.style(InlyTextStyle.SUBHEADLINE),
                color = colors.textSecondary,
                modifier = Modifier.align(Alignment.Center).padding(InlySpacing.xxl),
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.widthIn(max = InlySize.readableWidth).fillMaxWidth().fillMaxHeight(),
            contentPadding = PaddingValues(InlySpacing.l),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.s, Alignment.Bottom),
        ) {
            items(roots, key = { post -> post.id }) { post ->
                ChannelPostCard(
                    post = post,
                    title = title,
                    commentsEnabled = commentsEnabled,
                    canManage = canManage,
                    loadPhoto = loadPhoto,
                    onReact = onReact,
                    onPinPost = onPinPost,
                    onDeleteRequest = onDeleteRequest,
                )
            }
        }
    }
}

/** Карточка поста: подпись, время и правка, закреп, текст/фото/файл, реакции, комментарии и меню действий. */
@Composable
private fun ChannelPostCard(
    post: ChannelPost,
    title: String,
    commentsEnabled: Boolean,
    canManage: Boolean,
    loadPhoto: suspend (String) -> ImageBitmap?,
    onReact: (String, String) -> Unit,
    onPinPost: (String, Boolean) -> Unit,
    onDeleteRequest: (String) -> Unit,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Меню действий поста открыто.
    var menuOpen by remember(post.id) { mutableStateOf(false) }
    // Есть ли у поста доступные мне действия.
    val showMenu = hasChannelPostMenu(canManage, post)
    Column(
        modifier = Modifier.fillMaxWidth()
            .background(colors.surfaceCard, InlyRadius.cardShape)
            .border(InlySize.hairline, colors.surfaceCardStroke, InlyRadius.cardShape)
            .padding(InlySpacing.m),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xs),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
        ) {
            Text(
                text = channelAuthorName(post, title),
                style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
                color = colors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (post.pinned) ChannelPinnedLabel()
            if (showMenu) {
                Box {
                    ChannelPostMenuButton(onClick = { menuOpen = true })
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        modifier = Modifier.background(colors.surfaceCard),
                    ) {
                        if (canPinChannelPost(canManage, post)) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (post.pinned) DesktopStrings.unpin else DesktopStrings.pin,
                                        style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                                        color = colors.textPrimary,
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    onPinPost(post.id, !post.pinned)
                                },
                            )
                        }
                        if (canDeleteChannelPost(canManage, post)) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = DesktopStrings.channelDelete,
                                        style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                                        color = colors.error,
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    onDeleteRequest(post.id)
                                },
                            )
                        }
                    }
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
        ) {
            Text(
                text = TimeLabels.clock(post.createdAt),
                style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                color = colors.textSecondary,
                maxLines = 1,
            )
            if (post.editedAt != null && !post.deleted) {
                Text(
                    text = DesktopStrings.edited,
                    style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
        when {
            post.deleted -> Text(
                text = DesktopStrings.channelPostDeleted,
                style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                color = colors.textSecondary,
            )
            post.locked -> Text(
                text = DesktopStrings.channelPostLocked,
                style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                color = colors.textSecondary,
            )
            else -> {
                val text = post.text
                if (!text.isNullOrBlank()) {
                    Text(
                        text = text,
                        style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                        color = colors.textPrimary,
                    )
                }
                post.attachment?.let { attachment -> ChannelAttachmentBody(attachment, loadPhoto) }
            }
        }
        if (!post.deleted) {
            val reactions = remember(post.reactions, post.myReaction) { channelReactions(post) }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
            ) {
                reactions.forEach { reaction ->
                    ChannelReactionChip(
                        reaction = reaction,
                        onClick = { onReact(post.id, reaction.emoji) },
                    )
                }
                ChannelAddReactionButton(onPick = { emoji -> onReact(post.id, emoji) })
            }
            if (commentsEnabled) {
                Text(
                    text = DesktopStrings.channelComments(post.commentCount),
                    style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Метка закреплённого поста: иконка кита и «Закреплено». */
@Composable
private fun ChannelPinnedLabel() {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xxxs),
    ) {
        DesktopIconImage(icon = DesktopIcon.PIN, tint = colors.accent, size = InlySize.iconSmall)
        Text(
            text = DesktopStrings.channelPinned,
            style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
            color = colors.accent,
            maxLines = 1,
        )
    }
}

/** Кнопка меню поста: многоточие с подписью для VoiceOver. */
@Composable
private fun ChannelPostMenuButton(onClick: () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Box(
        modifier = Modifier.size(InlySize.roundButton)
            .clip(InlyRadius.circle)
            .clickable(onClick = onClick)
            .semantics { contentDescription = DesktopStrings.channelMenuMore },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "⋯",
            style = InlyDesktop.typography.style(InlyTextStyle.HEADLINE),
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

/** Вложение поста: фото лениво грузится из [loadPhoto] при создании элемента, шириной до 420 dp; не image или нет — имя. */
@Composable
private fun ChannelAttachmentBody(attachment: ChannelAttachment, loadPhoto: suspend (String) -> ImageBitmap?) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    if (attachment.mime.startsWith("image/")) {
        // Картинка живёт только пока элемент в композиции: ушёл с экрана — produceState отменяет загрузку и отпускает bitmap.
        val bitmap by produceState<ImageBitmap?>(initialValue = null, attachment.id) {
            value = try {
                loadPhoto(attachment.id)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                null
            }
        }
        val loaded = bitmap
        if (loaded != null) {
            val ratio = (loaded.width.toFloat() / loaded.height.coerceAtLeast(1).toFloat())
                .coerceIn(MIN_PHOTO_RATIO, MAX_PHOTO_RATIO)
            Image(
                bitmap = loaded,
                contentDescription = attachment.name ?: DesktopStrings.channelPhoto,
                contentScale = ContentScale.Crop,
                modifier = Modifier.widthIn(max = CHANNEL_PHOTO_WIDTH)
                    .heightIn(max = CHANNEL_PHOTO_WIDTH)
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(InlyRadius.capture)),
            )
            return
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        DesktopIconImage(icon = DesktopIcon.FILE, tint = colors.accent)
        Text(
            text = attachment.name ?: DesktopStrings.attachment,
            style = InlyDesktop.typography.style(InlyTextStyle.SUBHEADLINE_EMPHASIZED),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Чип реакции: клик ставит/снимает мою реакцию; моя выделена акцентом по `myReaction`. */
@Composable
private fun ChannelReactionChip(reaction: ChannelReaction, onClick: () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Text(
        text = "${reaction.emoji} ${reaction.count}",
        style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
        color = if (reaction.mine) colors.accent else colors.textPrimary,
        maxLines = 1,
        modifier = Modifier.clip(InlyRadius.capsule)
            .background(if (reaction.mine) colors.accent.copy(alpha = InlyOpacity.chipFill) else colors.controlFill)
            .clickable(onClick = onClick)
            .padding(horizontal = InlySpacing.s, vertical = InlySpacing.xxxs),
    )
}

/** Кнопка выбора стандартной реакции (набор как на Android), подпись локализована. */
@Composable
private fun ChannelAddReactionButton(onPick: (String) -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Меню выбора реакции открыто.
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier.clip(InlyRadius.capsule)
                .background(colors.controlFill)
                .clickable { open = true }
                .semantics { contentDescription = DesktopStrings.channelAddReaction }
                .padding(horizontal = InlySpacing.s, vertical = InlySpacing.xxxs),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "＋",
                style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.background(colors.surfaceCard),
        ) {
            CHANNEL_REACTION_EMOJIS.forEach { emoji ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = emoji,
                            style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                            color = colors.textPrimary,
                        )
                    },
                    onClick = {
                        open = false
                        onPick(emoji)
                    },
                )
            }
        }
    }
}

/** Поле ввода поста автора: скрепка (фото), текст, Enter — отправить; Shift+Enter — перевод строки. */
@Composable
private fun ChannelInput(
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onPickFile: (String) -> Unit,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Есть что отправить: кнопка залита акцентом, иначе — приглушена.
    val canSend = draft.isNotBlank()
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Row(
            modifier = Modifier.widthIn(max = InlySize.readableWidth).fillMaxWidth()
                .padding(start = InlySpacing.l, end = InlySpacing.l, top = InlySpacing.xs, bottom = InlySpacing.l)
                .heightIn(min = InlySize.composerMinHeight)
                .background(colors.surfaceCard, InlyRadius.cardShape)
                .border(InlySize.hairline, colors.surfaceCardStroke, InlyRadius.cardShape)
                .padding(horizontal = InlySpacing.xxs, vertical = InlySpacing.xxs),
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
            verticalAlignment = Alignment.Bottom,
        ) {
            DesktopIconButton(
                icon = DesktopIcon.ATTACH,
                description = DesktopStrings.channelAttachPhoto,
                onClick = { chooseChannelFile(onPickFile) },
                tint = colors.textSecondary,
            )
            Box(
                modifier = Modifier.weight(1f).heightIn(min = InlySize.roundButton).padding(vertical = InlySpacing.s),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = DesktopStrings.channelInputHint,
                        style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                        color = colors.textSecondary,
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    textStyle = InlyDesktop.typography.style(InlyTextStyle.BODY).copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accent),
                    maxLines = MAX_INPUT_LINES,
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(max = InlySize.composerMaxHeight)
                        .semantics { contentDescription = DesktopStrings.channelInputHint }
                        .onPreviewKeyEvent { event ->
                            val sends = event.type == KeyEventType.KeyDown && event.key == Key.Enter && !event.isShiftPressed
                            if (sends) onSend()
                            sends
                        },
                )
            }
            IconButton(
                onClick = onSend,
                enabled = canSend,
                modifier = Modifier.size(InlySize.roundButton)
                    .background(if (canSend) colors.accent else colors.controlFill, InlyRadius.circle),
            ) {
                DesktopIconImage(
                    icon = DesktopIcon.SEND,
                    tint = if (canSend) colors.onAccent else colors.textSecondary,
                    size = InlySize.icon,
                    description = DesktopStrings.send,
                )
            }
        }
    }
}

/** Полоса подтверждения удаления поста: вопрос и две кнопки — как подтверждение выхода из группы. */
@Composable
private fun ChannelDeleteConfirmStrip(onConfirm: () -> Unit, onCancel: () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(colors.error.copy(alpha = InlyOpacity.bannerFill))
            .padding(horizontal = InlySpacing.l, vertical = InlySpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        Text(
            text = DesktopStrings.channelDeleteConfirm,
            style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE_EMPHASIZED),
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = InlySize.buttonCompact)) {
            Text(
                text = DesktopStrings.cancel,
                style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = InlySize.buttonCompact)) {
            Text(
                text = DesktopStrings.channelDelete,
                style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE_EMPHASIZED),
                color = colors.error,
                maxLines = 1,
            )
        }
    }
}

/** Подпись вместо поля ввода у подписчика канала: писать посты может только автор. */
@Composable
private fun ChannelNoWriteBar() {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Text(
            text = DesktopStrings.channelWriteDenied,
            style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
            color = colors.textSecondary,
            modifier = Modifier.widthIn(max = InlySize.readableWidth).fillMaxWidth()
                .padding(start = InlySpacing.l, end = InlySpacing.l, top = InlySpacing.s, bottom = InlySpacing.l),
        )
    }
}

/** Системный диалог выбора фото/файла для поста: выбранный путь уходит в [onPick]. */
private fun chooseChannelFile(onPick: (String) -> Unit) {
    val dialog = FileDialog(null as Frame?, DesktopStrings.channelAttachPhoto, FileDialog.LOAD)
    dialog.isVisible = true
    dialog.file?.let { name -> onPick(File(dialog.directory, name).absolutePath) }
}
