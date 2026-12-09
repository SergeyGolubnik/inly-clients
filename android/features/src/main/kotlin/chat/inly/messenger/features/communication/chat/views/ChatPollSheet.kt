/*
 * ChatPollSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лист «Новый опрос» (C-0070): поле вопроса, 2–10 вариантов с удалением, переключатели «Несколько ответов»
 * и «Анонимный опрос» с пояснением, кнопка «Создать опрос» — активна только у годного опроса; рядом — лист
 * подтверждения закрытия опроса.
 * Зачем: опрос видят все участники группы, а закрытие необратимо (ADR-077), поэтому вопрос и варианты набираются в
 * отдельном листе, а закрытие спрашивает подтверждение. Фон листа — непрозрачный фон экрана (ERR-0114), поля ввода
 * появляются только у полностью открытого листа — клавиатура не всплывает во время анимации.
 * Связи: ChatPolls.Intents, ChatPolls.onPollSend; кит — InlyBottomSheet, InlyTextField, InlySwitchRow,
 * InlyPrimaryButton, InlyQuietButton, InlyIconButton. Аналог на iOS — ChatPollSheet.swift.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyDestructiveButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.controls.InlyTextField
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.models.messages.ChatPoll
import kotlinx.coroutines.delay

/** Сколько лист раскрывается анимацией, мс: поля ввода появляются после неё (ТЗ H-0094 п.6). */
private const val SHEET_OPEN_MILLIS = 300L

/**
 * Лист «Новый опрос»: вопрос и варианты уходят в [onSend]; [onDismiss] закрывает лист без отправки.
 */
@Composable
internal fun ChatPollSheet(
    onSend: (String, List<String>, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Вопрос опроса: до 255 знаков (groups.md § «Опросы»).
    var question by remember { mutableStateOf("") }
    // Варианты: два поля сразу, добавляются до десяти.
    var options by remember { mutableStateOf(listOf("", "")) }
    // Несколько ответов и анонимность: по умолчанию опрос обычный и с одним ответом.
    var multi by remember { mutableStateOf(false) }
    var anon by remember { mutableStateOf(false) }
    // Лист полностью открыт: поля ввода создаются только после анимации раскрытия.
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SHEET_OPEN_MILLIS)
        ready = true
    }
    InlyBottomSheet(
        title = stringResource(R.string.chat_poll_create_title),
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        if (ready) {
            PollForm(
                question = question,
                options = options,
                multi = multi,
                anon = anon,
                onQuestion = { value -> question = value.take(ChatPoll.MAX_QUESTION) },
                onOption = { index, value -> options = options.setOption(index, value) },
                onAddOption = { options = options + "" },
                onRemoveOption = { index -> options = options.filterIndexed { at, _ -> at != index } },
                onMulti = { value -> multi = value },
                onAnon = { value -> anon = value },
                onSend = { onSend(question.trim(), options.map(String::trim).filter(String::isNotEmpty), multi, anon) },
            )
        } else {
            // Лист ещё раскрывается: вместо полей — кольцо кита, фокус не перехватывается анимацией.
            InlyProgressIndicator()
        }
    }
}

/** Поля опроса: вопрос, варианты и переключатели; «Создать опрос» активна у годного опроса. */
@Composable
private fun PollForm(
    question: String,
    options: List<String>,
    multi: Boolean,
    anon: Boolean,
    onQuestion: (String) -> Unit,
    onOption: (Int, String) -> Unit,
    onAddOption: () -> Unit,
    onRemoveOption: (Int) -> Unit,
    onMulti: (Boolean) -> Unit,
    onAnon: (Boolean) -> Unit,
    onSend: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        // Подпись и поле вопроса.
        InlyText(text = stringResource(R.string.chat_poll_question), style = InlyTheme.typography.footnoteEmphasized)
        InlyTextField(
            value = question,
            onValueChange = onQuestion,
            placeholder = stringResource(R.string.chat_poll_question_hint),
        )
        InlyText(text = stringResource(R.string.chat_poll_options), style = InlyTheme.typography.footnoteEmphasized)
        options.forEachIndexed { index, option ->
            OptionField(
                index = index,
                text = option,
                canRemove = options.size > ChatPoll.MIN_OPTIONS,
                onChange = { value -> onOption(index, value.take(ChatPoll.MAX_OPTION)) },
                onRemove = { onRemoveOption(index) },
            )
        }
        if (options.size < ChatPoll.MAX_OPTIONS) {
            InlyQuietButton(title = stringResource(R.string.chat_poll_add_option), onClick = onAddOption)
        }
        InlySwitchRow(
            title = stringResource(R.string.chat_poll_multi),
            checked = multi,
            onCheckedChange = onMulti,
        )
        InlySwitchRow(
            title = stringResource(R.string.chat_poll_anon),
            checked = anon,
            onCheckedChange = onAnon,
            subtitle = stringResource(R.string.chat_poll_anon_hint),
        )
        InlyPrimaryButton(
            title = stringResource(R.string.chat_poll_send),
            onClick = onSend,
            enabled = ChatPoll.isValid(question.trim(), options.map(String::trim)),
        )
    }
}

/** Поле варианта [index]: подсказка «Вариант N»; у полей сверх двух — крестик удаления. */
@Composable
private fun OptionField(
    index: Int,
    text: String,
    canRemove: Boolean,
    onChange: (String) -> Unit,
    onRemove: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyTextField(
            value = text,
            onValueChange = onChange,
            placeholder = stringResource(R.string.chat_poll_option_hint, index + 1),
            modifier = Modifier.weight(1f),
        )
        if (canRemove) {
            // Крестик: вариант убирается из опроса, но меньше двух их не остаётся.
            InlyIconButton(
                icon = InlyIcon.REMOVE_ITEM,
                contentDescription = stringResource(R.string.chat_menu_delete),
                onClick = onRemove,
                style = InlyIconButtonStyle.MUTED,
            )
        }
    }
}

/** Лист подтверждения закрытия опроса: после него голоса не принимаются (ADR-077 п.2). */
@Composable
internal fun ChatPollCloseSheet(onConfirm: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    InlyBottomSheet(
        title = stringResource(R.string.chat_poll_close),
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        InlyHintText(text = stringResource(R.string.chat_poll_close_confirm))
        InlyDestructiveButton(title = stringResource(R.string.chat_poll_close), onClick = onConfirm)
        InlyQuietButton(
            title = stringResource(R.string.common_action_cancel),
            onClick = onDismiss,
            fullWidth = true,
        )
    }
}

/** Варианты с заменой одного: новое значение на месте [index]. */
private fun List<String>.setOption(index: Int, value: String): List<String> = mapIndexed { at, text ->
    if (at == index) value else text
}

@InlyPreviews
@Composable
private fun ChatPollSheetPreview() {
    InlyPreviewSurface {
        ChatPollSheet(onSend = { _, _, _, _ -> }, onDismiss = {})
        ChatPollCloseSheet(onConfirm = {}, onDismiss = {})
    }
}
