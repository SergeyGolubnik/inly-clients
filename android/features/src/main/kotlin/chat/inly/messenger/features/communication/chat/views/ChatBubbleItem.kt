/*
 * ChatBubbleItem.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: рисует одно сообщение ленты: имя отправителя группы, пузырь кита с цитатой, вложением, статусом,
 * подсветкой упоминаний (C-0052), карточкой превью ссылки (C-0053) и реакцией, сводку реакций участников группы;
 * видеокружок (C-0054) — кругом без фона пузыря, со временем и галочками под ним; опрос (C-0070) — карточкой вместо
 * текста; стикер (C-0072) — картинкой без пузыря, со временем и галочками на плашке поверх неё; долгое касание
 * открывает меню с реакциями и действиями по правам сообщения.
 * Зачем: строка сообщения знает только свои данные и набор действий; лента и ViewModel ей не нужны.
 * Связи: ChatMessageRow, ChatMessageActions, ChatPolls.Intents, ChatPollCard, StickerImage, ThumbnailDecoder; кит —
 * InlyMessageBubble, InlyVideoNoteBubble, InlyMessageMenu.
 */

package chat.inly.messenger.features.communication.chat.views

import android.text.format.Formatter
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentKind
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentLabels
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentModel
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentState
import chat.inly.messenger.designsystem.components.communication.InlyMessageBubble
import chat.inly.messenger.designsystem.components.communication.InlyMessageMenu
import chat.inly.messenger.designsystem.components.communication.InlyMessageStatus
import chat.inly.messenger.designsystem.components.communication.InlyVideoNoteBubble
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.components.labels.InlyChip
import chat.inly.messenger.designsystem.components.text.InlyHintKind
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTone
import chat.inly.messenger.features.communication.chat.ChatGeo
import chat.inly.messenger.features.communication.chat.ChatPolls
import chat.inly.messenger.features.communication.chat.model.ChatAttachmentUi
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.features.communication.chat.model.ChatReactionChip
import chat.inly.messenger.features.communication.chat.presentation.ChatFormat
import chat.inly.messenger.features.communication.preview.ChatPreviewData
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.MessagesTuning
import chat.inly.messenger.services.messages.voice.VoicePlayback
import chat.inly.messenger.services.stickers.StickerStore
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Сообщение ленты.
 *
 * @param row данные пузыря.
 * @param playback проигрывание голосовых: у какого сообщения играет и с какой скоростью.
 * @param fileOf файл вложения по имени в папке вложений.
 * @param actions действия над сообщением.
 * @param polls действия опроса: голос, отмена голоса, закрытие, список проголосовавших (C-0070).
 * @param stickerStore хранилище картинок стикеров (C-0072); `null` — виден только эмодзи.
 * @param geo действия геопозиции (C-0118).
 * @param isSharing это моя идущая трансляция: на карточке есть «Остановить».
 */
@Composable
internal fun ChatBubbleItem(
    row: ChatMessageRow,
    playback: VoicePlayback,
    fileOf: (String) -> File?,
    actions: ChatMessageActions,
    modifier: Modifier = Modifier,
    polls: ChatPolls.Intents = ChatPolls.Intents(),
    stickerStore: StickerStore? = null,
    geo: ChatGeo.Intents = ChatGeo.Intents(),
    isSharing: Boolean = false,
) {
    // Меню открыто.
    var menuOpen by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        // Своё — у правого края, чужое — у левого: туда же ложатся имя отправителя и сводка реакций.
        Column(horizontalAlignment = if (row.isMine) Alignment.End else Alignment.Start) {
            row.senderName?.let { name -> SenderName(name.resolve()) }
            // Видеокружок (C-0054): круг без фона пузыря вместо плитки видео.
            val note = row.attachment?.takeIf { it.videoNote }
            // Стикер (C-0072): картинка без фона пузыря вместо текста.
            val sticker = row.sticker
            val own = row.attachment?.takeIf { it.stickerEmoji != null }
            when {
                row.sos != null -> ChatSosCard(row, row.sos, actions) { menuOpen = true }
                row.arrival != null -> ChatArrivalCard(row, row.arrival, actions) { menuOpen = true }
                row.location != null ->
                    ChatLocationCard(row, row.location, actions, geo, isSharing) { menuOpen = true }
                sticker != null -> StickerItem(row, actions, onLongClick = { menuOpen = true }) { modifier ->
                    StickerImage(sticker = sticker, store = stickerStore, size = InlySize.sticker, modifier = modifier)
                }
                // Свой стикер (C-0126): вложение-картинка в том же виде.
                own != null -> StickerItem(row, actions, onLongClick = { menuOpen = true }) { modifier ->
                    OwnStickerImage(
                        emoji = own.stickerEmoji.orEmpty(),
                        picture = rememberThumbnail(own, fileOf),
                        size = InlySize.sticker,
                        modifier = modifier,
                    )
                }
                note != null -> VideoNoteItem(
                    row = row,
                    attachment = note,
                    fileOf = fileOf,
                    onDownload = { actions.onAttachment(row) },
                    onRetry = if (row.canRetry) ({ actions.onRetry(row) }) else null,
                    onLongClick = { menuOpen = true },
                )
                else -> MessageBubble(
                    row = row,
                    playback = playback,
                    fileOf = fileOf,
                    actions = actions,
                    polls = polls,
                    onLongClick = { menuOpen = true },
                )
            }
            if (row.reactions.isNotEmpty()) ReactionChips(row.reactions)
        }
        InlyMessageMenu(
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            reactions = if (row.canReact) REACTIONS else persistentListOf(),
            selectedReaction = row.reaction,
            onReact = { emoji ->
                menuOpen = false
                actions.onReact(row, emoji)
            },
            items = rowMenu(row, actions, polls) { menuOpen = false },
        )
    }
}

/**
 * Пузырь кита: текст или карточка опроса, вложение, цитата, подпись ошибки и превью ссылки; долгое касание открывает
 * меню ([onLongClick]).
 */
@Composable
private fun MessageBubble(
    row: ChatMessageRow,
    playback: VoicePlayback,
    fileOf: (String) -> File?,
    actions: ChatMessageActions,
    polls: ChatPolls.Intents,
    onLongClick: () -> Unit,
) {
    // Опрос строки: вместо текста пузыря рисуется карточка (C-0070).
    val poll = row.poll
    // Текст пузыря: у опроса его нет, карточка рисуется на месте превью ссылки.
    val text = if (poll == null) row.text.resolve() else ""
    // Упоминания «@Имя»: в группе подсвечиваются (C-0052); у опроса текста нет.
    val annotated = if (row.mentions.isEmpty() || poll != null) {
        null
    } else {
        mentionText(text, row.mentions, row.mentionsMe, row.isMine)
    }
    InlyMessageBubble(
        text = text,
        meta = row.meta.resolve(),
        isMine = row.isMine,
        showsTail = row.showsTail,
        status = row.status,
        statusLabel = row.statusLabel?.resolve(),
        header = row.header?.resolve(),
        quoteTitle = row.quoteTitle?.resolve(),
        quoteText = row.quoteText?.resolve(),
        onQuoteClick = if (row.replyToId != null) ({ actions.onQuote(row) }) else null,
        reaction = row.reaction,
        footnote = row.footnote?.resolve(),
        footnoteIsError = row.footnoteIsError,
        onFootnoteClick = if (row.canRetry) ({ actions.onRetry(row) }) else null,
        highlighted = row.highlighted,
        attachment = row.attachment?.let { rememberAttachmentModel(row, it, playback, fileOf) },
        onAttachmentClick = { actions.onAttachment(row) },
        onVoicePlay = { actions.onAttachment(row) },
        onVoiceSpeed = actions.onVoiceSpeed,
        markdown = row.rendersMarkdown,
        onLongClick = onLongClick,
        annotatedText = annotated,
        linkPreview = {
            // Опрос — карточкой вместо текста (C-0070), иначе — превью ссылки (C-0053).
            if (poll == null) LinkPreviewSlot(row, fileOf) else ChatPollCard(row, polls)
        },
    )
}

/**
 * Видеокружок в ленте (C-0054): круг без фона пузыря; «Переслано» — над ним, время и галочки — мелким текстом под
 * ним, как у фото без подписи; подпись ошибки отправки — тоже под кругом. Меню открывается долгим касанием круга.
 */
@Composable
private fun VideoNoteItem(
    row: ChatMessageRow,
    attachment: ChatAttachmentUi,
    fileOf: (String) -> File?,
    onDownload: () -> Unit,
    onRetry: (() -> Unit)?,
    onLongClick: () -> Unit,
) {
    // Файл кружка на телефоне: тем же способом, что и для открытия видео.
    val file = attachment.localFile?.let(fileOf)?.takeIf(File::exists)
    // Первый кадр — как у видео в пузыре.
    val thumbnail = rememberThumbnail(attachment, fileOf)
    // Во всю ширину ленты: своё — у правого края (InlyMessageBubble делает так же сам).
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (row.isMine) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
    ) {
        // «Переслано» над кругом, как у остальных пузырей.
        row.header?.let { label -> InlyHintText(text = label.resolve()) }
        InlyVideoNoteBubble(
            file = file,
            thumbnail = thumbnail,
            state = attachment.state,
            duration = attachment.durationMs?.let(ChatFormat::duration).orEmpty(),
            playLabel = stringResource(R.string.chat_videoNote_play),
            pauseLabel = stringResource(R.string.chat_videoNote_pause),
            onDownload = onDownload,
            onLongClick = onLongClick,
        )
        VideoNoteMeta(row)
        // Подпись ошибки отправки: касание повторяет отправку.
        row.footnote?.let { note ->
            InlyText(
                text = note.resolve(),
                modifier = if (onRetry == null) Modifier else Modifier.clickable(onClick = onRetry),
                style = InlyTheme.typography.caption,
                color = if (row.footnoteIsError) InlyTheme.colors.warning else InlyTheme.colors.textSecondary,
            )
        }
    }
}

/**
 * Стикер в ленте (C-0072): картинка [InlySize.sticker] без фона пузыря; «Переслано» и цитата ответа — над картинкой,
 * время и галочки — плашкой поверх правого нижнего угла. Касание картинки открывает меню сообщения, как долгое.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickerItem(
    row: ChatMessageRow,
    actions: ChatMessageActions,
    onLongClick: () -> Unit,
    picture: @Composable (Modifier) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (row.isMine) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
    ) {
        // «Переслано» над картинкой, как у остальных сообщений.
        row.header?.let { label -> InlyHintText(text = label.resolve()) }
        // Цитата ответа — над картинкой, как у фото.
        if (row.quoteTitle != null || row.quoteText != null) StickerQuote(row, actions)
        Box {
            picture(
                Modifier.combinedClickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.chat_menu_more),
                    // Не скачалась сама — касание качает, иначе открывает меню, как долгое.
                    onClick = {
                        val waits = row.attachment?.state == InlyAttachmentState.Download
                        if (waits) actions.onAttachment(row) else onLongClick()
                    },
                    onLongClick = onLongClick,
                ),
            )
            // Время и галочки — плашкой поверх правого нижнего угла картинки.
            StickerMetaPlate(row, modifier = Modifier.align(Alignment.BottomEnd).padding(InlySpacing.xs))
        }
        // Подпись ошибки отправки: касание повторяет отправку.
        row.footnote?.let { note ->
            InlyText(
                text = note.resolve(),
                modifier = if (row.canRetry) Modifier.clickable { actions.onRetry(row) } else Modifier,
                style = InlyTheme.typography.caption,
                color = if (row.footnoteIsError) InlyTheme.colors.warning else InlyTheme.colors.textSecondary,
            )
        }
    }
}

/** Цитата ответа над картинкой стикера: полоска акцента, кому отвечали, начало текста; касание ведёт к оригиналу. */
@Composable
internal fun StickerQuote(row: ChatMessageRow, actions: ChatMessageActions) {
    // Палитра темы: акцент полоски и подписи, вторичный цвет начала текста.
    val colors = InlyTheme.colors
    Column(
        modifier = Modifier
            .width(InlySize.sticker)
            .clickable(
                enabled = row.replyToId != null,
                role = Role.Button,
                onClick = { actions.onQuote(row) },
            )
            .drawBehind { drawRect(colors.accent, size = Size(InlySize.quoteBar.toPx(), size.height)) }
            .padding(start = InlySize.quoteBar + InlySpacing.xs, end = InlySpacing.xs),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs),
    ) {
        row.quoteTitle?.let { title ->
            InlyText(
                text = title.resolve(),
                style = InlyTheme.typography.captionBold,
                color = colors.accent,
                maxLines = 1,
            )
        }
        row.quoteText?.let { text ->
            InlyText(
                text = text.resolve(),
                style = InlyTheme.typography.caption,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

/** Время и галочки доставки под кружком: мелким текстом, как у фото без подписи. */
@Composable
private fun VideoNoteMeta(row: ChatMessageRow) {
    MetaRow(row = row, modifier = Modifier.padding(top = InlySpacing.xxs))
}

/** Время и галочки стикера на плашке поверх картинки: непрозрачный фон кита и его радиус (ERR-0114). */
@Composable
private fun StickerMetaPlate(row: ChatMessageRow, modifier: Modifier = Modifier) {
    MetaRow(
        row = row,
        modifier = modifier
            .clip(InlyRadius.capsule)
            .background(InlyTheme.colors.surfaceCard)
            .padding(horizontal = InlySpacing.xs, vertical = InlySpacing.xxxs),
    )
}

/** Время сообщения и галочки доставки одной строкой: у чужого сообщения галочек нет. */
@Composable
internal fun MetaRow(row: ChatMessageRow, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xxxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyHintText(text = row.meta.resolve(), kind = InlyHintKind.META)
        metaStatusIcon(row.status)?.let { icon ->
            InlyIconImage(
                icon = icon,
                contentDescription = row.statusLabel?.resolve(),
                tint = statusTint(row.status),
                size = InlySize.iconSmall,
            )
        }
    }
}

/** Значок галочек по статусу; у чужого сообщения его нет. */
internal fun metaStatusIcon(status: InlyMessageStatus): InlyIcon? = when (status) {
    InlyMessageStatus.NONE -> null
    InlyMessageStatus.SENDING -> InlyIcon.RETENTION
    InlyMessageStatus.SENT -> InlyIcon.MESSAGE_SENT
    InlyMessageStatus.DELIVERED, InlyMessageStatus.READ -> InlyIcon.MESSAGE_DELIVERED
    InlyMessageStatus.FAILED -> InlyIcon.ERROR_CIRCLE
}

/** Цвет галочек кита: прочитано — акцентом, «не отправлено» — предупреждением, иначе вторичным. */
@Composable
internal fun statusTint(status: InlyMessageStatus): Color = when (status) {
    InlyMessageStatus.READ -> InlyTheme.colors.accent
    InlyMessageStatus.FAILED -> InlyTheme.colors.warning
    else -> InlyTheme.colors.textSecondary
}

/** Быстрые реакции меню. */
private val REACTIONS = MessagesTuning.REACTIONS.toImmutableList()

/**
 * Текст пузыря с подсветкой упоминаний (C-0052): отрезки «@Имя» — цветом акцента кита и полужирным; если в тексте
 * упомянут я, у отрезков ещё и подложка акцента. Отрезки уже проверены ядром, длина всё равно ограничивается текстом.
 */
@Composable
private fun mentionText(
    text: String,
    mentions: List<ChatMention>,
    mentionsMe: Boolean,
    mine: Boolean,
): AnnotatedString {
    // Палитра и шрифт кита: акцент и полужирное начертание подписи.
    val accent = InlyTheme.colors.accent
    // Обычное упоминание — акцентом и полужирным; когда упомянут я — ещё и подложкой акцента.
    // На своём пузыре фон уже акцентный: упоминание только полужирным, иначе его не видно.
    val weight = InlyTheme.typography.bodyEmphasized.fontWeight
    val plain = if (mine) SpanStyle(fontWeight = weight) else SpanStyle(color = accent, fontWeight = weight)
    val style = if (mentionsMe) plain.copy(background = accent.copy(alpha = InlyOpacity.chipFill)) else plain
    return buildAnnotatedString {
        append(text)
        mentions.forEach { mention ->
            // Начало и конец отрезка в границах текста.
            val start = mention.offset.coerceIn(0, text.length)
            val end = mention.end.coerceIn(start, text.length)
            if (end > start) addStyle(style, start, end)
        }
    }
}

/** Имя отправителя группы над пузырём: мелким шрифтом кита, как подпись. */
@Composable
private fun SenderName(name: String) {
    InlyText(
        text = name,
        modifier = Modifier.padding(horizontal = InlySpacing.m, vertical = InlySpacing.xxs),
        style = InlyTheme.typography.caption,
        color = InlyTheme.colors.textSecondary,
        maxLines = 1,
    )
}

/** Сводка реакций группы под пузырём: «эмодзи число»; моя реакция — цветом акцента. */
@Composable
private fun ReactionChips(reactions: List<ChatReactionChip>) {
    Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
        reactions.forEach { chip ->
            InlyChip(
                title = "${chip.emoji} ${chip.count}",
                tone = if (chip.mine) InlyTone.ACCENT else InlyTone.OTHER,
            )
        }
    }
}

/** Модель вложения для кита: подпись, состояние, картинка и проигрывание голосового. */
@Composable
private fun rememberAttachmentModel(
    row: ChatMessageRow,
    attachment: ChatAttachmentUi,
    playback: VoicePlayback,
    fileOf: (String) -> File?,
): InlyAttachmentModel {
    // Файл, из которого рисуется картинка: фото — само фото, видео — его кадр.
    val thumbnail = rememberThumbnail(attachment, fileOf)
    // Контекст для размера файла словами.
    val context = LocalContext.current
    // Играет ли это голосовое и где сейчас.
    val isCurrent = playback.messageId == row.id
    val isPlaying = isCurrent && playback.isPlaying
    return InlyAttachmentModel(
        kind = attachment.kind,
        detail = detailOf(attachment, isCurrent, playback, context),
        state = attachment.state,
        aspect = attachment.aspect,
        thumbnail = thumbnail,
        title = attachment.name,
        isPlaying = isPlaying,
        progress = if (isCurrent && playback.durationMs > 0) {
            playback.positionMs.toFloat() / playback.durationMs
        } else {
            0f
        },
        speedTitle = if (attachment.kind == InlyAttachmentKind.VOICE) {
            stringResource(R.string.chat_voice_speed, speedText(playback.speed))
        } else {
            null
        },
        labels = InlyAttachmentLabels(
            download = stringResource(R.string.chat_attach_download),
            play = stringResource(R.string.chat_voice_play),
            pause = stringResource(R.string.chat_voice_pause),
            gone = stringResource(R.string.chat_attach_gone),
        ),
    )
}

/** Подпись под вложением: длительность голосового и видео, размер документа. */
private fun detailOf(
    attachment: ChatAttachmentUi,
    isCurrent: Boolean,
    playback: VoicePlayback,
    context: android.content.Context,
): String = when {
    attachment.kind == InlyAttachmentKind.VOICE ->
        ChatFormat.duration(if (isCurrent) playback.positionMs else attachment.durationMs ?: 0)
    attachment.kind == InlyAttachmentKind.VIDEO && attachment.durationMs != null ->
        ChatFormat.duration(attachment.durationMs)
    attachment.kind == InlyAttachmentKind.FILE -> Formatter.formatShortFileSize(context, attachment.sizeBytes)
    else -> ""
}

/** Скорость голосового без хвоста «.0»: «1», «1.5», «2». */
private fun speedText(speed: Float): String = if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()

/** Картинка вложения: читается в фоне; пока не готова — `null`. */
@Composable
private fun rememberThumbnail(attachment: ChatAttachmentUi, fileOf: (String) -> File?): ImageBitmap? {
    // Только фото и видео со скачанным файлом имеют картинку.
    val name = attachment.localFile.takeIf {
        attachment.kind == InlyAttachmentKind.PHOTO || attachment.kind == InlyAttachmentKind.VIDEO
    }
    return produceState<ImageBitmap?>(initialValue = null, name, attachment.state) {
        value = if (name == null || attachment.state != InlyAttachmentState.Ready) {
            null
        } else {
            withContext(Dispatchers.IO) {
                // Файл вложения и его картинка.
                val file = fileOf(name)?.takeIf(File::exists)
                val bitmap = when {
                    file == null -> null
                    attachment.kind == InlyAttachmentKind.VIDEO -> ThumbnailDecoder.video(file, THUMBNAIL_SIDE)
                    else -> ThumbnailDecoder.photo(file, THUMBNAIL_SIDE)
                }
                bitmap?.asImageBitmap()
            }
        }
    }.value
}

/**
 * Карточка превью ссылки под текстом пузыря (C-0053): полоска акцента, сайт, заголовок, описание и картинка.
 * Касание открывает ссылку в браузере.
 */
@Composable
private fun LinkPreviewSlot(row: ChatMessageRow, fileOf: (String) -> File?) {
    // Карточка нужна, только если ядро признало превью годным для текста.
    val preview = row.linkPreview ?: return
    LinkPreviewCard(preview, row.linkImage, fileOf)
}

/** Пункты меню сообщения по его правам; каждое действие сначала закрывает меню через [close]. */
@Composable
private fun rowMenu(
    row: ChatMessageRow,
    actions: ChatMessageActions,
    polls: ChatPolls.Intents,
    close: () -> Unit,
): ImmutableList<InlyMenuItem> {
    // Подписи пунктов.
    val reply = stringResource(R.string.chat_menu_reply)
    val copy = stringResource(R.string.chat_menu_copy)
    val edit = stringResource(R.string.chat_menu_edit)
    val forward = stringResource(R.string.chat_menu_forward)
    val pin = stringResource(if (row.isPinned) R.string.chat_list_unpin else R.string.chat_list_pin)
    val retry = stringResource(R.string.chat_menu_retry)
    val share = stringResource(R.string.chat_menu_share)
    val readAloud = stringResource(
        if (row.isReadingAloud) R.string.chat_menu_stopReading else R.string.chat_menu_readAloud,
    )
    // Подписи пунктов опроса: свой открытый закрывают, свой голос отзывают (C-0070).
    val closePoll = stringResource(R.string.chat_poll_close)
    val retractPoll = stringResource(R.string.chat_poll_retract)
    val keep = stringResource(R.string.chat_sticker_own_keep)
    val delete = stringResource(R.string.chat_menu_delete)
    val report = stringResource(R.string.chat_menu_report)
    // Пункты по правам: лямбда сначала закрывает меню.
    val items = mutableListOf<InlyMenuItem>()
    val add = { allowed: Boolean, title: String, action: () -> Unit ->
        if (allowed) {
            items += InlyMenuItem(title = title, onClick = {
                close()
                action()
            })
        }
    }
    add(row.canReply, reply) { actions.onReply(row) }
    add(row.copyText != null, copy) { actions.onCopy(row) }
    add(row.canEdit, edit) { actions.onEdit(row) }
    add(row.canShare, share) { actions.onShare(row) }
    add(row.canReadAloud, readAloud) { actions.onReadAloud(row) }
    add(!row.isDeleted && row.canForward, forward) { actions.onForward(row) }
    add(!row.isDeleted && row.canPin, pin) { actions.onTogglePin(row) }
    // Свой стикер собеседника — себе, если картинка уже здесь (C-0126).
    add(row.attachment?.stickerEmoji != null && row.attachment.localFile != null, keep) { actions.onKeepSticker(row) }
    add(row.canRetry, retry) { actions.onRetry(row) }
    add(row.canClosePoll, closePoll) { polls.close(row) }
    add(row.canRetractPoll, retractPoll) { polls.retract(row) }
    add(row.canReport, report) { actions.onReport(row) }
    add(true, delete) { actions.onDelete(row) }
    return items.toImmutableList()
}

/** Размер картинки вложения в ленте, пикселей по большей стороне. */
private const val THUMBNAIL_SIDE = 640

/**
 * Карточка превью ссылки в пузыре: полоска акцента слева, сайт, заголовок, описание и картинка во всю ширину.
 * Касание открывает ссылку в браузере телефона.
 */
@Composable
private fun LinkPreviewCard(
    preview: ChatMessageRow.ChatLinkPreviewUi,
    image: ChatAttachmentUi?,
    fileOf: (String) -> File?,
) {
    // Открытие ссылки — системным браузером.
    val uriHandler = LocalUriHandler.current
    // Палитра темы: акцент для полоски и сайта, вторичный цвет для описания.
    val colors = InlyTheme.colors
    // Полоска цвета акцента слева — как у цитаты ответа — рисуется фоном колонки: высота по содержимому без
    // IntrinsicSize (он занижал высоту картинки в узком пузыре, и время со следующим сообщением ложились на неё).
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.chat_link_preview_open),
            ) { uriHandler.openUri(preview.url) }
            .drawBehind { drawRect(colors.accent, size = Size(InlySize.quoteBar.toPx(), size.height)) }
            .padding(start = InlySize.quoteBar + InlySpacing.xs),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
    ) {
        // Сайт: мелким акцентом, как подпись цитаты.
        InlyText(
            text = preview.site.orEmpty(),
            style = InlyTheme.typography.captionBold,
            color = colors.accent,
            maxLines = 1,
        )
        // Заголовок страницы: полужирным, не больше двух строк.
        InlyText(text = preview.title, style = InlyTheme.typography.footnoteEmphasized, maxLines = 2)
        preview.description?.let { text ->
            // Описание страницы: вторичным цветом, не больше трёх строк.
            InlyText(
                text = text,
                style = InlyTheme.typography.footnote,
                color = colors.textSecondary,
                maxLines = 3,
            )
        }
        image?.let { picture -> LinkPreviewImage(picture, fileOf) }
    }
}

/** Картинка карточки во всю ширину: миниатюра из папки вложений, пока её нет — заглушка как у фото. */
@Composable
private fun LinkPreviewImage(image: ChatAttachmentUi, fileOf: (String) -> File?) {
    // Палитра темы: подложка заглушки.
    val colors = InlyTheme.colors
    // Пропорции кадра в пределах пузыря: вертикальные картинки не вытягивают ленту.
    val aspect = (image.aspect ?: DEFAULT_LINK_ASPECT).coerceIn(InlySize.mediaMinAspect, InlySize.mediaMaxAspect)
    // Миниатюра читается в фоне; пока её нет — подложка.
    val thumbnail = rememberThumbnail(image, fileOf)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(InlyRadius.bannerShape)
            .background(colors.controlFill),
    ) {
        thumbnail?.let { picture ->
            Image(
                bitmap = picture,
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/** Пропорции карточки без известного кадра: как у прямоугольной миниатюры. */
private const val DEFAULT_LINK_ASPECT = 1.9f

@InlyPreviews
@Composable
private fun ChatBubbleItemPreview() {
    InlyPreviewSurface {
        ChatBubbleItem(
            row = ChatPreviewData.incomingRow,
            playback = VoicePlayback(),
            fileOf = { null },
            actions = ChatMessageActions(),
        )
    }
}
