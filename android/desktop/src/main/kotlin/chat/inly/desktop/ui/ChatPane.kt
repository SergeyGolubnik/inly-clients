/*
 * ChatPane.kt
 * Inly · Десктоп · Чаты · Справа
 *
 * Что делает: правая панель окна десктопа — переписка выбранного контакта: заголовок с именем и кнопками
 * с аватаркой и кнопками «Позвонить»/«Видео», лента пузырей (свои справа цветом акцента, чужие слева карточкой), автопрокрутка
 * к последнему, поле ввода снизу (Enter — отправить, Shift+Enter — перевод строки) и кнопка «Прикрепить».
 * Вложения: превью фото 240 dp, строка «📎 имя · размер», «Скачать» для файла с сервера, полоска передачи;
 * файлы можно перетащить на ленту. Правый щелчок по пузырю — «Закрепить»/«Открепить»; под шапкой — плашка
 * закреплённых (PinnedBar, C-0056): щелчок прокручивает ленту к сообщению.
 * Зачем: раскладка «список слева, переписка справа» (ADR-054); колонка ленты не шире readableWidth и по центру
 * (ADR-049), поэтому на большом окне строки не растягиваются.
 * Связи: панель без состояния — сообщения, данные и колбэки приходят снаружи (DesktopApp); образец вёрстки —
 * Android ChatScreen, ChatComposer и кит InlyMessageBubble.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.AttachmentTransfer
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** Наибольшая ширина пузыря: доля от читаемой колонки, чтобы длинные сообщения не растягивались на окно. */
private const val BUBBLE_WIDTH_SHARE = 0.75f

/** Соотношение сторон фото, если сервер не прислал размеры кадра. */
private const val DEFAULT_PHOTO_ASPECT = 1.5f

/**
 * Правая панель: переписка. [title] — имя выбранного контакта (`null` — чат не выбран), [messages] — лента
 * старыми первыми, [onSend] — отправить текст, [onAttach] — отправить файл по пути (кнопка и перетаскивание),
 * [onOpenAttachment] — открыть файл вложения системой, [onDownload] — скачать вложение с сервера,
 * [attachmentPath] — где лежит файл вложения на этом компьютере (папку задаёт DesktopGraph),
 * [onCall] — позвонить выбранному контакту, [onVideoCall] — видеозвонок, [label] — записанное имя контакта
 * (`null` — имени нет), [onRename] — записать имя из диалога «Как записать?» (C-0042), [photo] — фото собеседника
 * (`null` — фото нет, аватарка показывает буквы), [pinnedIds] — закреплённые сообщения чата (C-0056),
 * [onPin] — закрепить/открепить, [onUnpinAll] — открепить все.
 */
@Composable
fun ChatPane(
    title: String?,
    messages: List<ChatMessage>,
    onSend: (String) -> Unit,
    initialDraft: String = "",
    onDraftChange: (String) -> Unit = {},
    onAttach: (String) -> Unit = {},
    onOpenAttachment: (ChatMessage) -> Unit = {},
    onDownload: (String) -> Unit = {},
    attachmentPath: (String) -> File = ::attachmentFile,
    onCall: () -> Unit = {},
    onVideoCall: () -> Unit = {},
    label: String? = null,
    onRename: (String) -> Unit = {},
    photo: AvatarPhoto? = null,
    pinnedIds: List<String> = emptyList(),
    onPin: (String, Boolean) -> Unit = { _, _ -> },
    onUnpinAll: () -> Unit = {},
    focusMessageId: String? = null,
    onFocusHandled: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    if (title == null) {
        Box(
            modifier = modifier.fillMaxSize().background(colors.screenBackground),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = DesktopStrings.pickChat,
                style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                color = colors.textSecondary,
            )
        }
        return
    }
    // Черновик (C-0046): свой у каждого чата, сохраняется в настройках и возвращается при открытии чата.
    var draft by remember(title) { mutableStateOf(initialDraft) }
    // Диалог имени: открыт кнопкой «Переименовать» в шапке; введённое имя уходит в onRename.
    var renameOpen by remember(title) { mutableStateOf(false) }
    // Положение ленты: плашка закрепа прокручивает к сообщению.
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Закреплённые этого чата, самые новые первыми.
    val pinned = remember(messages, pinnedIds) { pinnedOf(messages, pinnedIds) }
    Column(modifier = modifier.fillMaxSize().background(colors.screenBackground)) {
        // Шапка чата: аватарка и имя слева, «Переименовать», «Позвонить» и «Видео» справа — текстом, без своих иконок.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = InlySpacing.l, vertical = InlySpacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        ) {
            // Аватарка шапки меньше строки списка: шапка сама компактная (токен кита, не литерал).
            DesktopAvatar(name = title, photo = photo, size = InlySize.roundButton)
            Text(
                text = title,
                style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            ChatHeaderButton(DesktopStrings.rename) { renameOpen = true }
            ChatHeaderButton(DesktopStrings.call, onCall)
            ChatHeaderButton(DesktopStrings.videoCall, onVideoCall)
        }
        HorizontalDivider(thickness = InlySize.hairline, color = colors.surfaceCardStroke)
        PinnedBar(
            pinned = pinned,
            onShow = { id ->
                val position = messages.indexOfFirst { it.id == id }
                if (position >= 0) scope.launch { listState.animateScrollToItem(position) }
            },
            onUnpin = { id -> onPin(id, false) },
            onUnpinAll = onUnpinAll,
        )
        ChatFeed(
            messages = messages,
            listState = listState,
            pinnedIds = pinnedIds.toSet(),
            onPin = onPin,
            attachmentPath = attachmentPath,
            onAttach = onAttach,
            onOpenAttachment = onOpenAttachment,
            onDownload = onDownload,
            modifier = Modifier.weight(1f),
        )
        // Сообщение из поиска (C-0045): эффект объявлен после ленты — запускается позже её прокрутки вниз и перебивает её.
        LaunchedEffect(focusMessageId, messages.isEmpty()) {
            val position = focusMessageId?.let { id -> messages.indexOfFirst { it.id == id } } ?: -1
            if (position >= 0) {
                withFrameNanos { }
                listState.scrollToItem(position)
                onFocusHandled()
            }
        }
        HorizontalDivider(thickness = InlySize.hairline, color = colors.surfaceCardStroke)
        ChatInput(
            draft = draft,
            onDraftChange = {
                draft = it
                onDraftChange(it)
            },
            onAttach = onAttach,
            onSend = {
                val text = draft.trim()
                if (text.isNotEmpty()) {
                    onSend(text)
                    draft = ""
                }
            },
        )
    }
    if (renameOpen) {
        NameDialog(
            title = DesktopStrings.nameTitle,
            initial = label.orEmpty(),
            onSave = { name ->
                onRename(name)
                renameOpen = false
            },
            onDismiss = { renameOpen = false },
        )
    }
}

/** Кнопка шапки чата: «Позвонить» и «Видео» — текстом, без своих иконок. */
@Composable
private fun ChatHeaderButton(label: String, onClick: () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = InlySize.buttonCompact)) {
        Text(
            text = label,
            style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
            color = colors.accent,
            maxLines = 1,
        )
    }
}

/**
 * Лента сообщений: пузыри по сторонам, автопрокрутка к последнему, колонка по центру (ADR-049).
 * Лента принимает файлы, перетащенные из Finder или Проводника: каждый уходит в [onAttach].
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun ChatFeed(
    messages: List<ChatMessage>,
    listState: LazyListState,
    pinnedIds: Set<String>,
    onPin: (String, Boolean) -> Unit,
    attachmentPath: (String) -> File,
    onAttach: (String) -> Unit,
    onOpenAttachment: (ChatMessage) -> Unit,
    onDownload: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Новое сообщение — лента уходит к нему вниз.
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }
    // Приём файлов перетаскиванием: Compose Desktop отдаёт список путей DragData.FilesList.
    val dropTarget = remember(onAttach) {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                val files = (event.dragData() as? DragData.FilesList)?.readFiles().orEmpty()
                files.forEach(onAttach)
                return files.isNotEmpty()
            }
        }
    }
    Box(
        modifier = modifier.fillMaxWidth().dragAndDropTarget(
            shouldStartDragAndDrop = { event -> event.dragData() is DragData.FilesList },
            target = dropTarget,
        ),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.widthIn(max = InlySize.readableWidth).fillMaxWidth().fillMaxHeight(),
            contentPadding = PaddingValues(InlySpacing.l),
            // Немного сообщений прижимаются к полю ввода, как в ленте мобильного клиента.
            verticalArrangement = Arrangement.spacedBy(InlySpacing.s, Alignment.Bottom),
        ) {
            items(messages, key = { message -> message.id }) { message ->
                // Закреплено ли сообщение: в меню правого щелчка «Открепить» вместо «Закрепить».
                val isPinned = message.id in pinnedIds || message.clientId in pinnedIds
                ContextMenuArea(
                    items = {
                        if (message.deleted) {
                            emptyList()
                        } else {
                            listOf(
                                ContextMenuItem(if (isPinned) DesktopStrings.unpin else DesktopStrings.pin) {
                                    onPin(message.id, !isPinned)
                                },
                            )
                        }
                    },
                ) {
                    MessageBubble(
                        message = message,
                        attachmentPath = attachmentPath,
                        onOpenAttachment = onOpenAttachment,
                        onDownload = onDownload,
                        isPinned = isPinned,
                    )
                }
            }
        }
    }
}

/** Пузырь сообщения: своё справа акцентом, чужое слева карточкой; вложение — над подписью. */
@Composable
private fun MessageBubble(
    message: ChatMessage,
    attachmentPath: (String) -> File,
    onOpenAttachment: (ChatMessage) -> Unit,
    onDownload: (String) -> Unit,
    isPinned: Boolean = false,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Вложение удалённого сообщения не показываем: файла у собеседников уже нет.
    val attachment = message.attachment?.takeUnless { message.deleted }
    // Текст: удалённое у всех показывается пометкой; у вложения текст — подпись, её может не быть
    // (само вложение показывает строка «📎 имя · размер» ниже).
    val text = when {
        message.deleted -> DesktopStrings.deletedMessage
        !message.displayText.isNullOrBlank() -> message.displayText.orEmpty()
        else -> ""
    }
    // Своё сообщение — справа, чужое — слева, как в ките (хвостик у той стороны, где пузырь).
    val alignment = if (message.outgoing) Alignment.CenterEnd else Alignment.CenterStart
    // Угол со стороны хвостика острее: пузырь «смотрит» на своего отправителя.
    val shape = if (message.outgoing) {
        RoundedCornerShape(
            topStart = InlyRadius.banner,
            topEnd = InlyRadius.stripe,
            bottomEnd = InlyRadius.stripe,
            bottomStart = InlyRadius.banner,
        )
    } else {
        RoundedCornerShape(
            topStart = InlyRadius.stripe,
            topEnd = InlyRadius.banner,
            bottomEnd = InlyRadius.banner,
            bottomStart = InlyRadius.stripe,
        )
    }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Column(
            modifier = Modifier
                .widthIn(max = InlySize.readableWidth * BUBBLE_WIDTH_SHARE)
                .background(if (message.outgoing) colors.accent else colors.surfaceCard, shape)
                .padding(horizontal = InlySpacing.m, vertical = InlySpacing.s),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.xs),
        ) {
            if (attachment != null) {
                AttachmentBody(
                    attachment = attachment,
                    message = message,
                    attachmentPath = attachmentPath,
                    onOpenAttachment = onOpenAttachment,
                    onDownload = onDownload,
                )
            }
            if (isPinned) {
                Text(
                    text = "📌",
                    style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                    color = if (message.outgoing) colors.onAccent else colors.textSecondary,
                    maxLines = 1,
                )
            }
            if (text.isNotEmpty()) {
                Text(
                    text = text,
                    style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                    color = if (message.outgoing) colors.onAccent else colors.textPrimary,
                )
            }
        }
    }
}

/**
 * Вложение в пузыре: превью фото (240 dp, открывается системой), строка «📎 имя · размер», «Скачать», если файла
 * на компьютере нет, а на сервере он ещё лежит, и полоска передачи, пока файл грузится или скачивается.
 */
@Composable
private fun AttachmentBody(
    attachment: ChatAttachment,
    message: ChatMessage,
    attachmentPath: (String) -> File,
    onOpenAttachment: (ChatMessage) -> Unit,
    onDownload: (String) -> Unit,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Файл на этом компьютере: только его можно открыть системой и показать превью.
    val local = attachment.localFile?.let(attachmentPath)?.takeIf { file -> file.isFile }
    // Превью фото читается один раз на файл и его дату изменения (файлы вложений небольшие: до 2048 px).
    val preview: ImageBitmap? = if (attachment.kind == AttachmentKind.IMAGE && local != null) {
        remember(local.path, local.lastModified()) {
            runCatching { local.inputStream().use { stream -> loadImageBitmap(stream) } }.getOrNull()
        }
    } else {
        null
    }
    if (preview != null && local != null) {
        Image(
            bitmap = preview,
            contentDescription = attachment.name ?: DesktopStrings.attachment,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(InlySize.mediaWidth)
                .height(previewHeight(attachment))
                .clip(RoundedCornerShape(InlyRadius.capture))
                .clickable { onOpenAttachment(message) },
        )
    }
    Text(
        text = "📎 ${attachment.name ?: DesktopStrings.attachment} · ${sizeLabel(attachment.size)}",
        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
        color = if (message.outgoing) colors.onAccent else colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    if (local == null && attachment.available) {
        TextButton(
            onClick = { onDownload(message.id) },
            modifier = Modifier.heightIn(min = InlySize.buttonCompact),
        ) {
            Text(
                text = DesktopStrings.download,
                style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                color = if (message.outgoing) colors.onAccent else colors.accent,
            )
        }
    }
    if (attachment.transfer != AttachmentTransfer.IDLE) {
        // Полоска передачи: заполнение по доле, тонкая — как полоса голосового в ките.
        val track = if (message.outgoing) colors.onAccent.copy(alpha = InlyOpacity.partial) else colors.progressTrack
        Box(
            // Ширина полоски — как у превью: fillMaxWidth растягивал пузырь на всю ленту.
            modifier = Modifier.width(InlySize.mediaWidth).height(InlySize.voiceTrackHeight)
                .clip(InlyRadius.stripeShape)
                .background(track),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(attachment.progress.coerceIn(0f, 1f)).fillMaxHeight()
                    .background(if (message.outgoing) colors.onAccent else colors.accent),
            )
        }
    }
}

/** Высота превью фото: по размерам кадра с сервера, иначе 3:2 — лента не «прыгает» от кадра к кадру. */
private fun previewHeight(attachment: ChatAttachment): Dp {
    val width = attachment.width?.takeIf { value -> value > 0 }
    val height = attachment.height?.takeIf { value -> value > 0 }
    val aspect = if (width != null && height != null) {
        (width.toFloat() / height).coerceIn(InlySize.mediaMinAspect, InlySize.mediaMaxAspect)
    } else {
        DEFAULT_PHOTO_ASPECT
    }
    return InlySize.mediaWidth / aspect
}

/** Поле ввода и «Отправить»: Enter отправляет, Shift+Enter переносит строку; «+» выбирает файл. */
@Composable
private fun ChatInput(
    draft: String,
    onDraftChange: (String) -> Unit,
    onAttach: (String) -> Unit,
    onSend: () -> Unit,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Row(
            modifier = Modifier.widthIn(max = InlySize.readableWidth).fillMaxWidth()
                .padding(horizontal = InlySpacing.l, vertical = InlySpacing.m),
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // «+» без своей иконки: кнопка выбирает файл системным диалогом.
            OutlinedButton(
                onClick = { chooseFiles(onAttach) },
                modifier = Modifier.heightIn(min = InlySize.buttonCompact)
                    .semantics { contentDescription = DesktopStrings.attach },
            ) {
                Text(
                    text = "+",
                    style = InlyDesktop.typography.style(InlyTextStyle.CALLOUT),
                    color = colors.textPrimary,
                )
            }
            TextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier.weight(1f).onPreviewKeyEvent { event ->
                    // Enter отправляет; Shift+Enter остаётся переводом строки внутри поля.
                    val sends = event.type == KeyEventType.KeyDown && event.key == Key.Enter && !event.isShiftPressed
                    if (sends) onSend()
                    sends
                },
                placeholder = {
                    Text(
                        text = DesktopStrings.messageHint,
                        style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                        color = colors.textSecondary,
                    )
                },
                textStyle = InlyDesktop.typography.style(InlyTextStyle.BODY),
                maxLines = 6,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = colors.surfaceCard,
                    unfocusedContainerColor = colors.surfaceCard,
                    focusedIndicatorColor = colors.accent,
                    unfocusedIndicatorColor = colors.surfaceCardStroke,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.accent,
                ),
            )
            Button(
                onClick = onSend,
                enabled = draft.isNotBlank(),
                modifier = Modifier.heightIn(min = InlySize.buttonCompact),
                // Погашенная кнопка остаётся читаемой: текст вторичного цвета на заливке контрола.
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                    disabledContainerColor = colors.controlFill,
                    disabledContentColor = colors.textSecondary,
                ),
            ) {
                Text(
                    text = DesktopStrings.send,
                    style = InlyDesktop.typography.style(InlyTextStyle.CALLOUT),
                )
            }
        }
    }
}

/** Системный диалог выбора файлов: каждый выбранный файл уходит в [onAttach] своим путём. */
private fun chooseFiles(onAttach: (String) -> Unit) {
    val dialog = FileDialog(null as Frame?, DesktopStrings.attach, FileDialog.LOAD)
    dialog.isMultipleMode = true
    dialog.isVisible = true
    dialog.files.orEmpty().forEach { file -> onAttach(file.absolutePath) }
}
