/*
 * ChatComposerView.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: нижняя часть чата: круг предпросмотра записи видеокружка (C-0054), уведомление над полем (с кнопкой
 * «Открыть настройки» или «Баланс»), плашка превью ссылки, подсказки «@» в группе, поле ввода кита со скрепкой,
 * кнопкой стикеров (C-0072) и записью голосового или кружка, плашка «Запланировано: N» (C-0069); в группе в меню
 * скрепки есть «Опрос» (C-0070); у недоступного собеседника вместо поля — причина.
 * Зачем: собирает поле из кита по ChatUiState; разрешения на микрофон и камеру проверяет здесь, а решает ViewModel.
 * Связи: ChatUiState, ChatComposerActions, ChatPolls.Intents, ChatStickers.Intents, ThumbnailDecoder; кит —
 * InlyComposer, InlyVoiceControl, InlyVideoNoteRecorderView, InlyInlineBanner, InlyCard, InlyProgressIndicator,
 * InlyIconButton.
 */

package chat.inly.messenger.features.communication.chat.views

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.communication.InlyComposer
import chat.inly.messenger.designsystem.components.communication.InlyVideoNoteRecorderView
import chat.inly.messenger.designsystem.components.communication.InlyVoiceControl
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyContactRow
import chat.inly.messenger.designsystem.components.content.InlyInlineBanner
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatPolls
import chat.inly.messenger.features.communication.chat.ChatStickers
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.features.communication.chat.model.ChatNotice
import chat.inly.messenger.features.communication.presentation.initialsOf
import chat.inly.messenger.features.communication.preview.ChatPreviewData
import chat.inly.messenger.services.messages.videonote.AndroidVideoNoteHost
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Нижняя часть чата по состоянию [state]; действия — в [actions], [polls], [stickers] и [onLocation]. */
@Composable
internal fun ChatComposerView(
    state: ChatUiState,
    actions: ChatComposerActions,
    modifier: Modifier = Modifier,
    polls: ChatPolls.Intents = ChatPolls.Intents(),
    stickers: ChatStickers.Intents = ChatStickers.Intents(),
    onLocation: () -> Unit = {},
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // Круг записи кружка: над всем остальным, по центру.
        state.videoNote?.let { note -> VideoNotePreview(note, actions) }
        state.notice?.let { notice -> NoticeBanner(notice, actions) }
        if (state.canWrite) {
            // Отложенные вне ленты — их число видно над полем (C-0069).
            if (state.scheduled.isNotEmpty()) {
                ChatScheduledBar(count = state.scheduled.size, onClick = actions.onScheduledOpen)
            }
            state.linkPreviewBar?.let { bar -> LinkPreviewBar(bar, actions) }
            MentionSuggestions(state.composer.mentions, actions)
            Composer(state, actions, polls, stickers, onLocation)
        } else {
            state.writeBlocked?.let { reason ->
                InlyHintText(text = reason.resolve(), modifier = Modifier.padding(InlySpacing.l))
            }
        }
    }
}

/** Круг предпросмотра записи кружка (C-0054): кадр камеры, кольцо до предела и кнопка смены камеры. */
@Composable
private fun VideoNotePreview(note: ChatUiState.VideoNote, actions: ChatComposerActions) {
    InlyVideoNoteRecorderView(
        progress = note.progress,
        elapsed = note.elapsed,
        flipLabel = stringResource(R.string.chat_videoNote_flipCamera),
        onFlip = actions.onVideoNoteFlip,
        onHost = { owner, surface -> actions.onVideoNoteHost(AndroidVideoNoteHost(owner, surface)) },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Подсказки «@»: участники группы над полем; касание вставляет «@Имя » (C-0052). Пусто — списка нет. */
@Composable
private fun MentionSuggestions(
    suggestions: ImmutableList<ChatUiState.MentionSuggestion>,
    actions: ChatComposerActions,
) {
    if (suggestions.isEmpty()) return
    // Подпись списка для TalkBack.
    val listTitle = stringResource(R.string.chat_mention_suggestions)
    InlyCard(
        modifier = Modifier
            .padding(horizontal = InlySpacing.s, vertical = InlySpacing.xs)
            .semantics { contentDescription = listTitle },
        spacing = InlySpacing.xxs,
    ) {
        suggestions.forEach { suggestion ->
            // Имя участника; имени нет — «Участник» (его же и вставляем в текст).
            val name = suggestion.name.ifEmpty { stringResource(R.string.groups_member_unknown) }
            InlyContactRow(
                title = name,
                subtitle = "",
                initials = initialsOf(name),
                onClick = { actions.onMentionPicked(suggestion.copy(name = name)) },
                modifier = Modifier.padding(horizontal = InlySpacing.s),
            )
        }
    }
}

/** Плашка превью ссылки над полем ввода (C-0053): картинка, заголовок, сайт и крестик. */
@Composable
private fun LinkPreviewBar(bar: ChatUiState.LinkPreviewBar, actions: ChatComposerActions) {
    // Подпись крестика для TalkBack и строка загрузки вместо заголовка.
    val dismiss = stringResource(R.string.chat_link_preview_dismiss)
    val loading = stringResource(R.string.chat_link_preview_loading)
    // Заголовок: пока страница грузится, видно, что идёт загрузка.
    val title = if (bar.loading) loading else bar.title
    InlyCard(modifier = Modifier.padding(horizontal = InlySpacing.s, vertical = InlySpacing.xs)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LinkPreviewThumb(bar, actions.fileOf)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
            ) {
                // Заголовок страницы одной строкой, под ним сайт.
                InlyText(text = title, style = InlyTheme.typography.footnoteEmphasized, maxLines = 1)
                InlyText(
                    text = bar.site,
                    style = InlyTheme.typography.caption,
                    color = InlyTheme.colors.textSecondary,
                    maxLines = 1,
                )
            }
            // Крестик: превью этой ссылки больше не строится.
            InlyIconButton(
                icon = InlyIcon.CLOSE,
                contentDescription = dismiss,
                onClick = actions.onDismissLinkPreview,
                style = InlyIconButtonStyle.MUTED,
            )
        }
    }
}

/** Картинка плашки: миниатюра из папки вложений, при загрузке — кольцо кита. */
@Composable
private fun LinkPreviewThumb(bar: ChatUiState.LinkPreviewBar, fileOf: (String) -> File?) {
    // Палитра темы: подложка под картинку.
    val colors = InlyTheme.colors
    // Миниатюра читается в фоне из папки вложений.
    val thumbnail = rememberPreviewThumbnail(bar.imageFile, fileOf)
    Box(
        modifier = Modifier
            .size(InlySize.pinnedBarHeight)
            .clip(InlyRadius.bannerShape)
            .background(colors.controlFill),
        contentAlignment = Alignment.Center,
    ) {
        if (bar.loading) {
            InlyProgressIndicator()
        } else {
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
}

/** Миниатюра картинки превью из папки вложений: читается в фоне; пока её нет — `null`. */
@Composable
private fun rememberPreviewThumbnail(name: String?, fileOf: (String) -> File?): ImageBitmap? =
    produceState<ImageBitmap?>(initialValue = null, name) {
        value = name?.let { fileName ->
            withContext(Dispatchers.IO) {
                // Файл картинки в папке вложений и его уменьшенная копия.
                fileOf(fileName)?.takeIf(File::exists)?.let { file -> ThumbnailDecoder.photo(file, PREVIEW_SIDE) }
                    ?.asImageBitmap()
            }
        }
    }.value

/** Размер миниатюры плашки, пикселей по большей стороне: хватает на 48 dp. */
private const val PREVIEW_SIDE = 96

/** Уведомление над полем с одной кнопкой: настройки или «Скрыть». */
@Composable
private fun NoticeBanner(notice: ChatNotice, actions: ChatComposerActions) {
    // Подпись и действие кнопки по виду уведомления.
    val title = stringResource(
        if (notice.opensSettings) R.string.chat_attach_openSettings else R.string.common_action_hide,
    )
    InlyInlineBanner(
        icon = InlyIcon.ERROR_TRIANGLE,
        message = notice.text.resolve(),
        actionTitle = title,
        onClick = {
            if (notice.opensSettings) actions.onOpenSettings()
            actions.onDismissNotice()
        },
        modifier = Modifier.padding(horizontal = InlySpacing.s, vertical = InlySpacing.xs),
    )
}

/** Поле ввода кита со скрепкой, кнопкой стикеров и записью голосового или кружка. */
@Composable
private fun Composer(
    state: ChatUiState,
    actions: ChatComposerActions,
    polls: ChatPolls.Intents,
    stickers: ChatStickers.Intents,
    onLocation: () -> Unit,
) {
    // Состояние композера: текст, ответ, вложения и кнопка записи.
    val composer = state.composer
    InlyComposer(
        text = composer.text,
        onTextChange = actions.onTextChange,
        prompt = composer.placeholder?.resolve() ?: stringResource(R.string.chat_composer_placeholder),
        sendLabel = stringResource(R.string.chat_composer_send),
        canSend = composer.canSend,
        onSend = actions.onSend,
        accessoryTitle = composer.accessoryTitle?.resolve(),
        accessoryText = composer.accessoryText,
        cancelLabel = stringResource(R.string.common_action_cancel),
        onCancelAccessory = actions.onCancelAccessory,
        attachLabel = if (composer.canAttach) stringResource(R.string.chat_attach_menu) else null,
        attachMenu = if (composer.canAttach) {
            attachItems(
                actions = actions,
                polls = polls,
                canPoll = state.pollAvailable,
                // Место можно отправить тем же, кому и отметку: есть получатель, это не канал (C-0118).
                onLocation = onLocation.takeIf { state.geo.available && state.arrivalTarget != null },
            )
        } else {
            persistentListOf()
        },
        // Кнопка стикеров: наборы есть и сообщение не правится (C-0072).
        stickerLabel = if (state.canSticker) stringResource(R.string.chat_sticker_button) else null,
        onSticker = if (state.canSticker) stickers.open else null,
        voice = composer.voice?.let { voice -> ComposerVoice(voice, actions) },
        // Правка уходит сразу: «Отправить позже» ей не предлагается (C-0069).
        onSendLongPress = if (composer.editing) null else actions.onSendLater,
    )
}

/**
 * Пункты меню скрепки: фото, камера, видео, документ, геопозиция и, в группе, опрос — личные чаты
 * опросов не знают (ADR-077 п.1).
 */
@Composable
private fun attachItems(
    actions: ChatComposerActions,
    polls: ChatPolls.Intents,
    canPoll: Boolean,
    onLocation: (() -> Unit)?,
): ImmutableList<InlyMenuItem> {
    // Обычные вложения.
    val items = mutableListOf(
        InlyMenuItem(stringResource(R.string.chat_attach_photos), actions.onGallery),
        InlyMenuItem(stringResource(R.string.chat_attach_camera), actions.onCamera),
        InlyMenuItem(stringResource(R.string.chat_attach_videoAndroid), actions.onVideo),
        InlyMenuItem(stringResource(R.string.chat_attach_document), actions.onDocument),
    )
    onLocation?.let { items += InlyMenuItem(stringResource(R.string.chat_location_title), it) }
    if (canPoll) items += InlyMenuItem(stringResource(R.string.chat_attach_poll), polls.create)
    return items.toImmutableList()
}

/** Кнопка записи: голосовое или кружок (C-0054); разрешения на микрофон и камеру проверяются в момент касания. */
@Composable
private fun ComposerVoice(voice: ChatUiState.Voice, actions: ChatComposerActions): InlyVoiceControl {
    // Микрофон и камера выданы ли на момент касания.
    val context = LocalContext.current
    return InlyVoiceControl(
        recordLabel = stringResource(
            if (voice.videoMode) R.string.chat_videoNote_record else R.string.chat_voice_record,
        ),
        cancelHint = stringResource(R.string.chat_voice_slideCancel),
        lockLabel = stringResource(R.string.chat_voice_lock),
        deleteLabel = stringResource(R.string.chat_menu_delete),
        sendLabel = stringResource(R.string.chat_composer_send),
        onStart = {
            actions.onVoiceStart(
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED,
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED,
            )
        },
        onCancel = actions.onVoiceCancel,
        onLock = actions.onVoiceLock,
        onFinish = actions.onVoiceFinish,
        isRecording = voice.isRecording,
        isLocked = voice.isLocked,
        elapsed = voice.elapsed,
        videoMode = voice.videoMode,
        modeLabel = stringResource(
            if (voice.videoMode) {
                R.string.chat_videoNote_switchToVoice
            } else {
                R.string.chat_videoNote_switchToVideo
            },
        ),
    )
}

@InlyPreviews
@Composable
private fun ChatComposerViewPreview() {
    // Состояние с готовым превью ссылки над полем.
    val state = ChatPreviewData.state.copy(
        linkPreviewBar = ChatUiState.LinkPreviewBar(
            url = "https://example.org/a",
            title = "Example Domain",
            site = "example.org",
            imageFile = null,
            loading = false,
        ),
    )
    InlyPreviewSurface {
        ChatComposerView(state = state, actions = ChatComposerActions())
    }
}

@InlyPreviews
@Composable
private fun ChatComposerViewLoadingPreview() {
    // Состояние, где превью ссылки ещё загружается.
    val state = ChatPreviewData.state.copy(
        linkPreviewBar = ChatUiState.LinkPreviewBar(
            url = "https://example.org/a",
            title = "example.org",
            site = "example.org",
            imageFile = null,
            loading = true,
        ),
    )
    InlyPreviewSurface {
        ChatComposerView(state = state, actions = ChatComposerActions())
    }
}
