/*
 * InlyComposer.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: нижняя панель чата — «скрепка» (меню вложений), кнопка стикеров (C-0072), многострочное поле, кнопка
 * «Отправить», а при пустом
 * поле — микрофон голосового: удержать — запись, влево — отмена, вверх — замок. Над полем — необязательная полоска
 * «Ответ <имени>» или «Изменение сообщения» с цитатой и крестиком; во время записи поле прячется под строкой записи
 * (таймер и подсказка), но остаётся в композиции — иначе теряется фокус и клавиатура уходит (ERR-0237 iOS).
 * Долгое нажатие на круглую кнопку отправки — необязательное действие «Отправить позже» (C-0069).
 * Зачем: чат «как в WhatsApp» (владелец 12.10); тексты и подписи TalkBack приходят готовыми (ADR-0009).
 * Связи: InlyVoiceControl, InlyVoiceHoldButton, InlyDropdownMenu, InlyIconButton; экран чата и чат гостя в звонке.
 * Аналог на iOS — InlyComposer.swift.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.controls.InlyDropdownMenu
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.components.layout.InlyParagraphDirection
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Композер чата. [text] и [onTextChange] — поле; [prompt] — подсказка пустого поля; [sendLabel] — подпись «Отправить»;
 * [canSend] — можно отправить; [onSend] — отправить.
 *
 * Необязательное: [accessoryTitle] и [accessoryText] — полоска «Ответ» или «Изменение» ([cancelLabel],
 * [onCancelAccessory] — её крестик); [attachLabel] и [attachMenu] — «скрепка» с меню; [stickerLabel] и [onSticker] —
 * кнопка стикеров внутри поля справа (C-0072, C-0126); [voice] — микрофон голосового
 * вместо «Отправить» при пустом поле; [onSendLongPress] — долгое нажатие на круглую кнопку отправки («Отправить
 * позже», C-0069), `null` — обычное поведение.
 */
@Composable
public fun InlyComposer(
    text: String,
    onTextChange: (String) -> Unit,
    prompt: String,
    sendLabel: String,
    canSend: Boolean,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    accessoryTitle: String? = null,
    accessoryText: String? = null,
    cancelLabel: String = "",
    onCancelAccessory: () -> Unit = {},
    attachLabel: String? = null,
    attachMenu: ImmutableList<InlyMenuItem> = persistentListOf(),
    stickerLabel: String? = null,
    onSticker: (() -> Unit)? = null,
    voice: InlyVoiceControl? = null,
    onSendLongPress: (() -> Unit)? = null,
) {
    // Идёт ли запись голосового: поле прячется, но не убирается.
    val recording = voice?.isRecording == true
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(InlyTheme.colors.screenBackground)
            .padding(horizontal = InlySpacing.screenSide, vertical = InlySpacing.s),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xs),
    ) {
        accessoryTitle?.let { title -> Accessory(title, accessoryText, cancelLabel, onCancelAccessory) }
        Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.s), verticalAlignment = Alignment.Bottom) {
            if (!recording && attachLabel != null && attachMenu.isNotEmpty()) AttachButton(attachLabel, attachMenu)
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.BottomEnd) {
                val hasSticker = stickerLabel != null && onSticker != null
                val endInset = if (hasSticker) InlySize.touchTarget else InlySpacing.m
                Field(text, onTextChange, prompt, hidden = recording, endInset = endInset)
                // Кнопка стикеров — внутри поля справа: полю достаётся ширина строки (C-0126); во время записи её нет.
                if (!recording && stickerLabel != null && onSticker != null) {
                    InlyIconButton(InlyIcon.EMOJI, stickerLabel, onClick = onSticker, style = InlyIconButtonStyle.MUTED)
                }
                if (voice != null && recording) RecordingRow(voice)
            }
            TrailingButton(
                text = text,
                canSend = canSend,
                sendLabel = sendLabel,
                onSend = onSend,
                voice = voice,
                replying = accessoryTitle != null,
                onLongPress = onSendLongPress,
            )
        }
    }
}

/** Полоска над полем: «Ответ <имени>» или «Изменение сообщения» с цитатой и крестиком. */
@Composable
private fun Accessory(title: String, text: String?, cancelLabel: String, onCancel: () -> Unit) {
    // Палитра темы.
    val colors = InlyTheme.colors
    Row(
        modifier = Modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(InlySize.quoteBar).fillMaxHeight().background(colors.accent))
        Column(modifier = Modifier.weight(1f)) {
            InlyText(text = title, style = InlyTheme.typography.captionBold, color = colors.accent, maxLines = 1)
            text?.let { InlyText(it, style = InlyTheme.typography.caption, color = colors.textSecondary, maxLines = 1) }
        }
        InlyIconButton(InlyIcon.CLOSE, cancelLabel, onCancel, style = InlyIconButtonStyle.MUTED)
    }
}

/** «Скрепка» с меню вложений. */
@Composable
private fun AttachButton(label: String, menu: ImmutableList<InlyMenuItem>) {
    // Меню раскрыто.
    var expanded by remember { mutableStateOf(false) }
    Box {
        InlyIconButton(InlyIcon.ATTACH, label, onClick = { expanded = true }, style = InlyIconButtonStyle.MUTED)
        InlyDropdownMenu(expanded = expanded, onDismiss = { expanded = false }, items = menu)
    }
}

/** Поле ввода: растёт до [InlySize.composerMaxHeight], потом прокручивается; на время записи прозрачное. */
@Composable
private fun Field(text: String, onTextChange: (String) -> Unit, prompt: String, hidden: Boolean, endInset: Dp) {
    // Палитра темы.
    val colors = InlyTheme.colors
    // Значение с курсором: текст, заменённый снаружи (выбор «@Имя», правка), ставит курсор в конец — иначе набранное
    // дальше вклеивалось внутрь вставки (C-0052).
    var value by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    // Последний текст снаружи: сравнение с ним, а не с полем, не теряет быстрый ввод, пока состояние догоняет.
    var external by remember { mutableStateOf(text) }
    if (text != external) {
        external = text
        if (text != value.text) value = TextFieldValue(text, TextRange(text.length))
    }
    InlyParagraphDirection(text = text) {
        BasicTextField(
            value = value,
            onValueChange = { next ->
                value = next
                if (next.text != text) onTextChange(next.text)
            },
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (hidden) 0f else 1f)
                .heightIn(min = InlySize.composerMinHeight, max = InlySize.composerMaxHeight)
                .background(colors.surfaceCard, InlyRadius.bannerShape)
                .border(InlySize.hairline, colors.surfaceCardStroke, InlyRadius.bannerShape)
                .padding(start = InlySpacing.m, end = endInset, top = InlySpacing.s, bottom = InlySpacing.s),
            enabled = !hidden,
            textStyle = InlyTheme.typography.body.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) InlyText(text = prompt, color = colors.textSecondary, maxLines = 1)
                    inner()
                }
            },
        )
    }
}

/** Строка записи: красная точка, таймер и подсказка; с замком — корзина вместо подсказки. */
@Composable
private fun RecordingRow(voice: InlyVoiceControl) {
    // Палитра темы.
    val colors = InlyTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.composerMinHeight)
            .background(colors.surfaceCard, InlyRadius.bannerShape)
            .padding(horizontal = InlySpacing.m),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyIconImage(InlyIcon.RECORD, contentDescription = null, tint = colors.error, size = InlySize.iconSmall)
        InlyText(text = voice.elapsed, style = InlyTheme.typography.bodyEmphasized, maxLines = 1)
        if (voice.isLocked) {
            Box(modifier = Modifier.weight(1f))
            InlyIconButton(InlyIcon.DELETE, voice.deleteLabel, voice.onCancel, style = InlyIconButtonStyle.MUTED)
        } else {
            InlyHintText(text = voice.cancelHint, modifier = Modifier.weight(1f))
            InlyIconImage(InlyIcon.LOCK, voice.lockLabel, tint = colors.textSecondary, size = InlySize.iconSmall)
        }
    }
}

/** Кнопка справа: «Отправить» записи с замком, микрофон при пустом поле или «Отправить» текста. */
@Composable
private fun TrailingButton(
    text: String,
    canSend: Boolean,
    sendLabel: String,
    onSend: () -> Unit,
    voice: InlyVoiceControl?,
    replying: Boolean,
    onLongPress: (() -> Unit)?,
) {
    when {
        voice != null && voice.isRecording && voice.isLocked ->
            RoundSend(voice.sendLabel, active = true, onClick = voice.onFinish)
        voice != null && (voice.isRecording || (text.isBlank() && !replying)) -> InlyVoiceHoldButton(voice)
        else -> RoundSend(sendLabel, active = canSend, onClick = onSend, onLongClick = onLongPress)
    }
}

/**
 * Круглая кнопка «Отправить»: самолётик в круге (владелец 15.10), как в WhatsApp. [onLongClick] — долгое нажатие
 * («Отправить позже», C-0069); `null` — кнопка реагирует только на касание.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RoundSend(label: String, active: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    // Палитра темы.
    val colors = InlyTheme.colors
    Box(
        modifier = Modifier
            .size(InlySize.touchTarget)
            .background(if (active) colors.accent else colors.surfaceCard, InlyRadius.circle)
            .combinedClickable(enabled = active, role = Role.Button, onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        InlyIconImage(
            icon = InlyIcon.SEND,
            contentDescription = label,
            tint = if (active) colors.onAccent else colors.textSecondary,
        )
    }
}

@InlyPreviews
@Composable
private fun InlyComposerPreview() {
    // Образец команд голосового для превью.
    val voice = InlyVoiceControl("Record", "Slide to cancel", "Lock", "Delete", "Send", {}, {}, {}, {})
    InlyPreviewSurface {
        InlyComposer("", {}, "Message", "Send", canSend = false, onSend = {}, voice = voice)
        InlyComposer("Hi there", {}, "Message", "Send", canSend = true, onSend = {})
        InlyComposer(
            text = "",
            onTextChange = {},
            prompt = "Message",
            sendLabel = "Send",
            canSend = false,
            onSend = {},
            accessoryTitle = "Reply to Anna",
            accessoryText = "Hello! How are you?",
            cancelLabel = "Cancel",
        )
        InlyComposer("", {}, "Message", "Send", false, {}, voice = voice.copy(isRecording = true, elapsed = "0:07"))
    }
}
