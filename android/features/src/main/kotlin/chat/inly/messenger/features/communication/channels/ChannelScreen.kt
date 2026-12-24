/*
 * ChannelScreen.kt
 * Inly Android · Общение · Каналы · Экран канала
 *
 * Что делает: показывает канал: шапка с названием и числом подписчиков (касание — «Инфо о канале»), у автора меню
 * переключателя комментариев, плашка ожидания ключа, лента снизу вверх с закрепом, реакциями, просмотрами и
 * комментариями, меню поста по долгому нажатию, поле ввода только у автора; ветка комментариев — нижним листом.
 * Зачем: C-0073 Ф5 (ADR-080, protocol/channels.md) — подписчик читает, ставит реакции и комментирует, автор пишет,
 * правит свой живой пост, закрепляет и удаляет любой пост.
 * Связи: ChannelViewModel, ChannelUiState, ChannelComments; кит — InlyChatTopBar, InlyCard, InlyChip,
 * InlyDropdownMenu, InlyComposer, InlyQuietButton, InlyHintText, InlyStatusText. Аналог на iOS — ChannelScreen.swift.
 */

package chat.inly.messenger.features.communication.channels

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.communication.InlyChatTopBar
import chat.inly.messenger.designsystem.components.communication.InlyComposer
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.controls.InlyDropdownMenu
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.components.labels.InlyChip
import chat.inly.messenger.designsystem.components.layout.inlyChatBackdrop
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyStatusKind
import chat.inly.messenger.designsystem.components.text.InlyStatusText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTone
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.features.communication.chat.presentation.ChatFormat
import chat.inly.messenger.features.communication.chat.views.ChatViewerHost
import chat.inly.messenger.features.communication.chat.views.ThumbnailDecoder
import chat.inly.messenger.features.communication.presentation.initialsOf
import chat.inly.messenger.features.communication.preview.PreviewGroups
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.services.channels.ChannelPost
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.messages.AttachmentFiles
import chat.inly.messenger.services.messages.AttachmentPreparer
import chat.inly.messenger.services.messages.PrepareFailure
import chat.inly.messenger.services.messages.PrepareOutcome
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.time.ZoneId

/** Реакции, которые можно поставить посту. */
private val REACTION_EMOJIS = listOf("👍", "❤️", "😂", "😮", "😢", "🔥")

/** Разделитель частей подписи поста. */
private const val META_SEPARATOR = " · "

/** Размер миниатюры фото в ленте и композере, пикселей по большей стороне. */
private const val PHOTO_SIDE = 640

/**
 * Экран канала: [onBack] закрывает экран, [onOpenInfo] открывает «Инфо о канале» (общий экран группы).
 */
@Composable
public fun ChannelScreen(
    viewModel: ChannelViewModel,
    onBack: () -> Unit,
    onOpenInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Состояние канала; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onAppear()
        onStopOrDispose { }
    }
    // Последний номер поста: отметка прочитанного идёт после показа ленты, а не только загрузки.
    val lastNum = state.posts.maxOfOrNull { it.num }
    LaunchedEffect(lastNum) {
        if (lastNum != null) viewModel.onPostsShown(lastNum)
    }
    ChannelContent(
        state = state,
        viewModel = viewModel,
        onBack = onBack,
        onOpenInfo = onOpenInfo,
        modifier = modifier,
    )
}

/** Экран канала без ViewModel-обвязки: состояние [state], намерения — [viewModel]. */
@Composable
private fun ChannelContent(
    state: ChannelUiState,
    viewModel: ChannelViewModel,
    onBack: () -> Unit,
    onOpenInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .inlyChatBackdrop()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        ChannelHeader(state = state, viewModel = viewModel, onBack = onBack, onOpenInfo = onOpenInfo)
        if (state.waitingKey) {
            InlyHintText(
                text = stringResource(R.string.channels_waitingKey),
                modifier = Modifier.padding(horizontal = InlySpacing.l, vertical = InlySpacing.xs),
            )
        }
        state.error?.let { error ->
            InlyStatusText(
                text = error.resolve(),
                kind = InlyStatusKind.WARNING,
                modifier = Modifier.padding(horizontal = InlySpacing.l, vertical = InlySpacing.xs),
            )
        }
        ChannelFeed(state = state, viewModel = viewModel, modifier = Modifier.weight(1f))
        if (state.canPost) ChannelComposer(state = state, viewModel = viewModel)
    }
    state.commentsBranch?.let { branch ->
        ChannelCommentsSheet(
            branch = branch,
            commentsEnabled = state.comments,
            onDraftChange = viewModel::onCommentsDraftChange,
            onSend = viewModel::onSendComment,
            onDismiss = viewModel::closeComments,
        )
    }
}

/** Шапка канала: название, подписчики, «Инфо о канале» и меню автора. */
@Composable
private fun ChannelHeader(
    state: ChannelUiState,
    viewModel: ChannelViewModel,
    onBack: () -> Unit,
    onOpenInfo: () -> Unit,
) {
    InlyChatTopBar(
        title = state.title,
        initials = initialsOf(state.title),
        backLabel = stringResource(R.string.common_action_close),
        onBack = onBack,
        onTitleClick = onOpenInfo,
        modifier = Modifier.background(InlyTheme.colors.screenBackground),
        subtitle = state.subscriberText.resolve(),
        actions = { if (state.canPost) ChannelMenu(state = state, viewModel = viewModel) },
    )
}

/** Меню автора в шапке: переключатель комментариев канала. */
@Composable
private fun ChannelMenu(state: ChannelUiState, viewModel: ChannelViewModel) {
    // Меню открыто.
    var expanded by remember { mutableStateOf(false) }
    InlyIconButton(
        icon = InlyIcon.MORE,
        contentDescription = stringResource(R.string.channels_menu_more),
        onClick = { expanded = true },
    )
    // Пункт меню: текущее состояние переключателя комментариев.
    val title = stringResource(if (state.comments) R.string.channels_comments_off else R.string.channels_comments_on)
    InlyDropdownMenu(
        expanded = expanded,
        onDismiss = { expanded = false },
        items = persistentListOf(
            InlyMenuItem(
                title = title,
                onClick = {
                    expanded = false
                    viewModel.toggleComments()
                },
            ),
        ),
    )
}

/** Пока вкладка скрыта, новые посты меняют индексы. Восстанавливаем тот же пост с тем же отступом. */
@Composable
private fun rememberChannelList(posts: List<ChannelUiState.Post>): LazyListState = rememberSaveable(
    saver = listSaver(
        save = { list: LazyListState ->
            // Сохраняем ключ из видимого кадра и запасной индекс на случай отсутствия поста.
            val index = list.firstVisibleItemIndex
            val key = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.key
            listOf(key, index, list.firstVisibleItemScrollOffset)
        },
        restore = { (key, index, offset) ->
            // При холодном старте лента может быть ещё пуста.
            val current = posts.indexOfFirst { it.id == key }
            LazyListState(if (current >= 0) current else index as Int, offset as Int)
        },
    ),
) { LazyListState() }

/** Лента постов снизу вверх, как чат; пусто — подсказка. */
@Composable
private fun ChannelFeed(state: ChannelUiState, viewModel: ChannelViewModel, modifier: Modifier = Modifier) {
    // Посты в порядке показа снизу вверх: у `reverseLayout` новый пост — первый элемент.
    val reversed = state.posts.asReversed()
    // Сохраняем позицию чтения при обновлениях и возврате на экран.
    val list = rememberChannelList(reversed)
    // Ответ отправки и обновление ленты приходят независимо. Новейший пост уже может быть чужим.
    val target = state.scrollToPostId
    // Пока строки нет, запрос остаётся в модели.
    val index = target?.let { id -> reversed.indexOfFirst { it.id == id } }
    LaunchedEffect(target, index) {
        if (target != null && index != null && index >= 0) {
            list.scrollToItem(index)
            viewModel.onPostScrolled(target)
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        if (reversed.isEmpty()) {
            InlyHintText(
                text = stringResource(R.string.channels_empty),
                modifier = Modifier.align(Alignment.Center).padding(InlySpacing.xxl),
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = list,
            reverseLayout = true,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(InlySpacing.s),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
        ) {
            items(reversed, key = { it.id }) { post ->
                ChannelPostCard(
                    post = post,
                    canPost = state.canPost,
                    comments = state.comments,
                    media = state.media,
                    viewModel = viewModel,
                )
            }
        }
    }
}

/** Пост канала: текст или заглушка, подпись, закреп, реакции, комментарии; долгое нажатие — меню. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelPostCard(
    post: ChannelUiState.Post,
    canPost: Boolean,
    comments: Boolean,
    media: ImmutableMap<String, String?>,
    viewModel: ChannelViewModel,
) {
    // Меню поста открыто.
    var menuOpen by remember { mutableStateOf(false) }
    // Вопрос «Удалить этот пост?» открыт.
    var confirmDelete by remember { mutableStateOf(false) }
    Box {
        InlyCard(
            modifier = Modifier.combinedClickable(
                onClick = {},
                onLongClick = { menuOpen = true },
            ),
        ) {
            if (post.pinned) InlyChip(title = stringResource(R.string.channels_pinned), tone = InlyTone.ACCENT)
            when {
                post.deleted -> InlyHintText(text = stringResource(R.string.channels_post_deleted))
                post.locked -> InlyHintText(text = stringResource(R.string.channels_post_locked))
                else -> PostContent(post = post, media = media, viewModel = viewModel)
            }
            InlyHintText(text = postMeta(post))
            if (post.reactions.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
                    post.reactions.forEach { reaction ->
                        ReactionChip(reaction = reaction, postId = post.id, viewModel = viewModel)
                    }
                }
            }
            // Под удалённым постом остаются чужие ответы — их можно читать (ERR-0363).
            if (comments && (!post.deleted || post.commentCount > 0)) {
                InlyQuietButton(
                    title = stringResource(R.string.channels_comments_button, post.commentCount),
                    onClick = { viewModel.openComments(post.id) },
                )
            }
        }
        InlyDropdownMenu(
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            items = postMenu(
                post = post,
                canPost = canPost,
                viewModel = viewModel,
                close = { menuOpen = false },
                onDelete = { confirmDelete = true },
            ),
        )
    }
    if (confirmDelete) {
        InlyConfirmDialog(
            title = stringResource(R.string.channels_delete_post_confirm),
            message = "",
            confirmTitle = stringResource(R.string.common_action_delete),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = {
                confirmDelete = false
                viewModel.onDelete(post.id)
            },
            onDismiss = { confirmDelete = false },
            destructive = true,
        )
    }
}

/** Содержимое поста: фото над текстом; у не-фото вложения показывается имя файла. */
@Composable
private fun PostContent(
    post: ChannelUiState.Post,
    media: ImmutableMap<String, String?>,
    viewModel: ChannelViewModel,
) {
    // Фото поста — над текстом.
    post.photoId?.let { photoId ->
        PostPhoto(post = post, photoId = photoId, media = media, viewModel = viewModel)
    }
    if (post.photoId == null) {
        post.attachmentName?.takeIf { it.isNotBlank() }?.let { name ->
            InlyHintText(text = name)
        }
    }
    post.text?.takeIf { it.isNotBlank() }?.let { text -> InlyText(text = text) }
}

/** Фото поста: картинка над текстом, заглушка при загрузке, подпись при недоступном файле. */
@Composable
private fun PostPhoto(
    post: ChannelUiState.Post,
    photoId: String,
    media: ImmutableMap<String, String?>,
    viewModel: ChannelViewModel,
) {
    // Файл вложения запрашивается один раз: VM помнит загруженные и идущие загрузки.
    LaunchedEffect(photoId) { viewModel.loadMedia(photoId) }
    // Загруженный файл: ключ в карте без пути — вложение недоступно.
    val path = media[photoId]
    val loaded = media.containsKey(photoId)
    // Открыт просмотр фото на весь экран.
    var viewing by remember(photoId) { mutableStateOf(false) }
    if (loaded && path == null) {
        // Недоступное вложение: имя файла или «Фото» вместо картинки.
        val label = post.attachmentName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.channels_photo)
        InlyHintText(text = label)
        return
    }
    // Палитра темы для подложки заглушки.
    val colors = InlyTheme.colors
    // Миниатюра фото читается в фоне; пока её нет — заглушка.
    val photo = rememberPhoto(path)
    // Пропорции картинки; до загрузки — широкая заглушка.
    val aspect = photo?.let { it.width.toFloat() / it.height } ?: InlySize.mediaMaxAspect
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(InlyRadius.bannerShape)
            .background(colors.controlFill)
            .clickable(enabled = photo != null, role = Role.Button) { if (photo != null) viewing = true },
    ) {
        // Высота по ширине пузыря и пропорции картинки, но не выше предела.
        val height = if (photo == null) InlySize.captureMaxHeight else minOf(maxWidth / aspect, InlySize.qrScanner)
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = stringResource(R.string.channels_photo),
                modifier = Modifier.fillMaxWidth().height(height),
                contentScale = ContentScale.Crop,
            )
        } else {
            // Заглушка, пока картинка читается.
            Box(modifier = Modifier.fillMaxWidth().height(height))
        }
    }
    if (viewing && path != null) {
        // Просмотр на весь экран — существующим компонентом чата.
        ChatViewerHost(
            viewer = ChatUiState.Viewer(AttachmentKind.IMAGE, photoId),
            fileOf = { viewModel.mediaFile(photoId) },
            onClose = { viewing = false },
        )
    }
}

/** Картинка из файла [path], читается в фоне; `null` — файла нет или он ещё не готов. */
@Composable
private fun rememberPhoto(path: String?): ImageBitmap? = produceState<ImageBitmap?>(initialValue = null, path) {
    value = if (path == null) {
        null
    } else {
        withContext(Dispatchers.IO) {
            // Файл вложения и его уменьшенная картинка.
            val file = File(path).takeIf(File::exists)
            file?.let { ThumbnailDecoder.photo(it, PHOTO_SIDE) }?.asImageBitmap()
        }
    }
}.value

/** Чип реакции [reaction] на посте [postId]: касание ставит или снимает её. */
@Composable
private fun ReactionChip(reaction: ChannelUiState.Reaction, postId: String, viewModel: ChannelViewModel) {
    // Подпись реакции: эмодзи и число поставивших.
    val title = reaction.emoji + " " + reaction.count
    InlyChip(
        title = title,
        tone = if (reaction.mine) InlyTone.ACCENT else InlyTone.OTHER,
        modifier = Modifier.clickable(role = Role.Button) { viewModel.onReact(postId, reaction.emoji) },
    )
}

/** Подпись поста [post]: автор, время, «изменено» и просмотры. */
@Composable
private fun postMeta(post: ChannelUiState.Post): String = buildList {
    // Автор поста.
    add(post.author.resolve())
    // Время поста на языке и в поясе телефона.
    add(ChatFormat.time(post.createdAt, LocalConfiguration.current.locales[0], ZoneId.systemDefault()))
    if (post.edited) add(stringResource(R.string.channels_post_edited))
    // Просмотры поста формой множественного числа.
    add(pluralStringResource(R.plurals.channels_views, post.views, post.views))
}.joinToString(META_SEPARATOR)

/** Меню поста [post]: реакции, правка своего живого поста, закреп и удаление по правам. */
@Composable
private fun postMenu(
    post: ChannelUiState.Post,
    canPost: Boolean,
    viewModel: ChannelViewModel,
    close: () -> Unit,
    onDelete: () -> Unit,
): ImmutableList<InlyMenuItem> = buildList {
    if (!post.deleted) {
        REACTION_EMOJIS.forEach { emoji ->
            add(
                InlyMenuItem(
                    title = emoji,
                    onClick = {
                        close()
                        viewModel.onReact(post.id, emoji)
                    },
                ),
            )
        }
    }
    if (post.mine && !post.deleted && !post.locked) {
        add(
            InlyMenuItem(
                title = stringResource(R.string.channels_menu_edit),
                onClick = {
                    close()
                    viewModel.onEdit(post.id)
                },
            ),
        )
    }
    if (canPost && !post.deleted) {
        add(
            InlyMenuItem(
                title = stringResource(if (post.pinned) R.string.channels_menu_unpin else R.string.channels_menu_pin),
                onClick = {
                    close()
                    viewModel.onPin(post.id, !post.pinned)
                },
            ),
        )
    }
    if ((canPost || post.mine) && !post.deleted) {
        add(
            InlyMenuItem(
                title = stringResource(R.string.channels_menu_delete),
                onClick = {
                    close()
                    onDelete()
                },
            ),
        )
    }
}.toImmutableList()

/** Поле ввода поста у автора; при правке — плашка «Изменение» с отменой. */
@Composable
private fun ChannelComposer(state: ChannelUiState, viewModel: ChannelViewModel) {
    // Выбор фото из галереи: только картинки (Photo Picker), без разрешений на всё хранилище.
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.onPickPhoto(it.toString()) }
    }
    // Скрепка с пунктом «Прикрепить фото»; при правке фото не прикладывается.
    val attachLabel = if (state.editingId == null) stringResource(R.string.channels_attach_photo) else null
    // Пункты меню скрепки: один пункт «Прикрепить фото».
    val attachMenu = if (state.editingId == null) {
        persistentListOf(
            InlyMenuItem(
                title = stringResource(R.string.channels_attach_photo),
                onClick = {
                    pickPhoto.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
            ),
        )
    } else {
        persistentListOf()
    }
    Column {
        state.pendingPhoto?.let { photo ->
            ComposerPhoto(photo = photo, enabled = !state.posting, viewModel = viewModel)
        }
        if (state.posting) {
            InlyProgressIndicator(
                modifier = Modifier.padding(horizontal = InlySpacing.l, vertical = InlySpacing.xs),
            )
        }
        InlyComposer(
            text = state.draft,
            onTextChange = viewModel::onDraftChange,
            prompt = stringResource(R.string.channels_input_placeholder),
            sendLabel = stringResource(R.string.channels_action_send),
            canSend = (state.draft.isNotBlank() || state.pendingPhoto != null) && !state.posting,
            onSend = viewModel::onSend,
            accessoryTitle = state.editingId?.let { stringResource(R.string.channels_edit_title) },
            cancelLabel = stringResource(R.string.common_action_cancel),
            onCancelAccessory = viewModel::onCancelEdit,
            attachLabel = attachLabel,
            attachMenu = attachMenu,
        )
    }
}

/** Выбранное фото в композере: миниатюра и крестик убрать. */
@Composable
private fun ComposerPhoto(
    photo: ChannelUiState.PendingPhoto,
    enabled: Boolean,
    viewModel: ChannelViewModel,
) {
    // Файл подготовленного фото в папке вложений.
    val file = remember(photo.localFile) { viewModel.fileOf(photo.localFile) }
    // Миниатюра читается в фоне; пока её нет — подложка.
    val preview = rememberPhoto(file.absolutePath)
    // Палитра темы для подложки миниатюры.
    val colors = InlyTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = InlySpacing.screenSide, vertical = InlySpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(InlySize.markHeader)
                .clip(InlyRadius.captureShape)
                .background(colors.controlFill),
            contentAlignment = Alignment.Center,
        ) {
            if (preview != null) {
                Image(
                    bitmap = preview,
                    contentDescription = stringResource(R.string.channels_photo),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                InlyHintText(text = stringResource(R.string.channels_photo))
            }
        }
        InlyIconButton(
            icon = InlyIcon.CLOSE,
            contentDescription = stringResource(R.string.common_action_close),
            onClick = viewModel::onRemovePhoto,
            style = InlyIconButtonStyle.MUTED,
            enabled = enabled,
        )
    }
}

/**
 * Канал известен, но сборка без сервиса каналов: экран не открывается и сразу закрывается — в обычный чат
 * канал не перенаправляется.
 */
@Composable
public fun ChannelUnavailableScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { onBack() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(InlyTheme.colors.screenBackground),
    )
}

/** Действия-заглушки для превью. */
private fun previewActions(): ChannelViewModel.ChannelActions = object : ChannelViewModel.ChannelActions {
    /** Пустая лента. */
    override fun posts(groupId: String): Flow<List<ChannelPost>> = flowOf(emptyList())

    /** Пустые комментарии. */
    override fun comments(groupId: String, postId: String): Flow<List<ChannelPost>> = flowOf(emptyList())

    /** Ключ есть. */
    override fun waitingKey(groupId: String): Flow<Boolean> = flowOf(false)

    /** Синхронизация — успех. */
    override suspend fun sync(groupId: String): GroupResult<Unit> = GroupResult.Done(Unit)

    /** Отправка — успех. */
    override suspend fun send(
        groupId: String,
        text: String?,
        parentId: String?,
        attachmentId: String?,
    ): GroupResult<ChannelPost> = GroupResult.Failed(chat.inly.messenger.services.groups.GroupFailure.OTHER)

    /** Загрузка вложения — отказ. */
    override suspend fun uploadAttachment(
        groupId: String,
        file: File,
        mime: String,
        name: String?,
    ): GroupResult<String> = GroupResult.Failed(chat.inly.messenger.services.groups.GroupFailure.OTHER)

    /** Файл вложения — нет. */
    override suspend fun media(attachmentId: String): File? = null

    /** Правка — успех. */
    override suspend fun edit(groupId: String, postId: String, text: String): GroupResult<ChannelPost> =
        GroupResult.Failed(chat.inly.messenger.services.groups.GroupFailure.OTHER)

    /** Удаление — успех. */
    override suspend fun delete(groupId: String, postId: String): GroupResult<ChannelPost> =
        GroupResult.Failed(chat.inly.messenger.services.groups.GroupFailure.OTHER)

    /** Реакция — успех. */
    override suspend fun react(groupId: String, postId: String, emoji: String?): GroupResult<ChannelPost> =
        GroupResult.Failed(chat.inly.messenger.services.groups.GroupFailure.OTHER)

    /** Закреп — успех. */
    override suspend fun pin(groupId: String, postId: String, pinned: Boolean): GroupResult<ChannelPost> =
        GroupResult.Failed(chat.inly.messenger.services.groups.GroupFailure.OTHER)

    /** Прочитано — пусто. */
    override suspend fun markRead(groupId: String, num: Long) = Unit

    /** Комментарии — успех. */
    override suspend fun setComments(groupId: String, on: Boolean): GroupResult<Unit> = GroupResult.Done(Unit)
}

/** Группа канала для превью. */
private fun previewGroup(): Group = Group(
    id = "preview",
    title = "News",
    photoVersion = null,
    myRole = GroupRole.OWNER,
    myMemberId = "me",
    joinApproval = false,
    muted = false,
    memberCount = 2,
    createdAt = 0,
    kind = GroupKind.CHANNEL,
    comments = true,
    subscriberCount = 12,
    channelEp = 1,
)

/** Подготовка вложений для превью: фото не готовится. */
private fun previewPreparer(): AttachmentPreparer = object : AttachmentPreparer {
    /** Фото — отказ. */
    override suspend fun photo(source: String, hd: Boolean): PrepareOutcome =
        PrepareOutcome.Failed(PrepareFailure.UNSUPPORTED)

    /** Видео — отказ. */
    override suspend fun video(source: String, hd: Boolean): PrepareOutcome =
        PrepareOutcome.Failed(PrepareFailure.UNSUPPORTED)

    /** Документ — отказ. */
    override suspend fun document(source: String): PrepareOutcome =
        PrepareOutcome.Failed(PrepareFailure.UNSUPPORTED)

    /** Голосовое — отказ. */
    override suspend fun voice(recording: File, durationMs: Int): PrepareOutcome =
        PrepareOutcome.Failed(PrepareFailure.UNSUPPORTED)
}

/** Папка вложений для превью: файлов нет. */
private fun previewFiles(): AttachmentFiles = object : AttachmentFiles {
    /** Сохранение — пустое имя. */
    override fun save(input: InputStream, extension: String, fileName: String?): String = ""

    /** Запись — пустое имя. */
    override fun write(bytes: ByteArray, extension: String, fileName: String?): String = ""

    /** Файл — несуществующий. */
    override fun file(name: String): File = File(name)

    /** Удаление — пусто. */
    override fun remove(name: String) = Unit

    /** Копия — нет. */
    override fun duplicate(name: String): String? = null

    /** Размер — ноль. */
    override fun totalSize(): Long = 0L

    /** Очистка — пусто. */
    override fun removeAll() = Unit
}

/** ViewModel канала для превью без сети. */
private fun previewViewModel(): ChannelViewModel = ChannelViewModel(
    groupId = "preview",
    channels = previewActions(),
    groups = PreviewGroups(GroupEntry(previewGroup(), emptyList())),
    preparer = previewPreparer(),
    files = previewFiles(),
)

@InlyPreviews
@Composable
private fun ChannelScreenPreview() {
    InlyTheme {
        ChannelScreen(
            viewModel = viewModel { previewViewModel() },
            onBack = {},
            onOpenInfo = {},
        )
    }
}

@InlyPreviews
@Composable
private fun ChannelUnavailableScreenPreview() {
    InlyTheme {
        ChannelUnavailableScreen(onBack = {})
    }
}
