/*
 * ChatPollCard.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: карточка опроса внутри пузыря (C-0070): вопрос, вид опроса («Опрос»/«Анонимный опрос», «Опрос закрыт»),
 * варианты строками — одиночный выбор кружком, несколько ответов квадратиком; при показе итога строка заливается
 * долей и у варианта стоит процент, мой выбор отмечен акцентом; внизу число голосов, по касанию — список
 * проголосовавших (только в неанонимном опросе).
 * Зачем: итог считают клиенты (ADR-077), голос уходит тихим сервисным сообщением; карточка только показывает готовые
 * числа и отдаёт касания, решения «что можно» приняты в строке ленты. Фон доли — непрозрачный цвет кита (ERR-0114).
 * Связи: ChatMessageRow.poll, ChatPollUi, ChatPolls.Intents; кит — InlyText, InlyHintText, InlyPrimaryButton; рисуется
 * ChatBubbleItem. Аналог на iOS — ChatPollCard.swift.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.text.InlyHintKind
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatPolls
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.features.communication.chat.model.ChatPollUi
import chat.inly.messenger.features.communication.preview.ChatPreviewData
import kotlinx.collections.immutable.persistentListOf

/** Разделитель подписей карточки: «Анонимный опрос · Опрос закрыт». */
private const val SEPARATOR = " · "

/**
 * Карточка опроса в пузыре строки [row]; касания уходят в [polls].
 */
@Composable
internal fun ChatPollCard(row: ChatMessageRow, polls: ChatPolls.Intents, modifier: Modifier = Modifier) {
    // Опрос строки: сообщение без опроса карточки не имеет.
    val poll = row.poll ?: return
    // Выбранные варианты до «Голосовать»: в опросе с несколькими ответами отмечаются локально.
    var picked by remember(poll) { mutableStateOf(poll.options.indices.filter { poll.options[it].mine }) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
    ) {
        // Вопрос опроса: полужирным, как заголовок карточки.
        InlyText(text = poll.question, style = InlyTheme.typography.bodyEmphasized, maxLines = 3)
        InlyHintText(text = kindLine(poll))
        poll.options.forEachIndexed { index, option ->
            OptionRow(poll = poll, option = option, selected = index in picked) {
                // Касание варианта: одиночный выбор голосует сразу, несколько — только отмечает.
                if (!poll.canVote) {
                    return@OptionRow
                }
                if (poll.multi) {
                    picked = if (index in picked) picked - index else (picked + index).sorted()
                } else {
                    polls.vote(row.id, listOf(index))
                }
            }
        }
        // Отмеченные варианты ещё не отправлены: голос уходит кнопкой (C-0070).
        if (poll.multi && poll.canVote && picked.sorted() != poll.options.indices.filter { poll.options[it].mine }) {
            InlyPrimaryButton(
                title = stringResource(R.string.chat_poll_vote),
                onClick = { polls.vote(row.id, picked.sorted()) },
                size = InlyButtonSize.COMPACT,
            )
        }
        VotesRow(row = row, poll = poll, polls = polls)
    }
}

/** Вид опроса строкой: «Опрос» или «Анонимный опрос», с пометками «Несколько ответов» и «Опрос закрыт». */
@Composable
private fun kindLine(poll: ChatPollUi): String {
    // Вид по анонимности: имена проголосовавших видны только в обычном опросе (ADR-077 п.4).
    val kind = stringResource(if (poll.anon) R.string.chat_poll_kind_anon else R.string.chat_poll_kind_public)
    // Без пометки множественный опрос неотличим от одиночного: значки вариантов одинаково круглые.
    val multi = if (poll.multi) SEPARATOR + stringResource(R.string.chat_poll_multi) else ""
    val closed = if (poll.closed) SEPARATOR + stringResource(R.string.chat_poll_closed) else ""
    return kind + multi + closed
}

/**
 * Строка варианта: отметка выбора, текст и, когда итог показан, процент голосов; фон строки залит долей варианта.
 */
@Composable
private fun OptionRow(poll: ChatPollUi, option: ChatPollUi.Option, selected: Boolean, onClick: () -> Unit) {
    // Палитра темы: выбранное — акцентом, полоса доли — непрозрачным цветом фона (ERR-0114).
    val colors = InlyTheme.colors
    // Форма отметки: одиночный выбор — кружок, несколько ответов — квадратик.
    val shape = if (poll.multi) InlyRadius.bannerShape else InlyRadius.circle
    // Доля варианта от проголосовавших, 0…1: ею заливается фон строки.
    val share = if (poll.votersCount == 0) 0f else option.count.toFloat() / poll.votersCount
    // Процент варианта словами: «67%».
    val percent = "${option.percent}%"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(InlyRadius.capsule)
            .then(
                if (poll.showResults && share > 0f) {
                    Modifier.drawBehind {
                        drawRect(colors.screenBackground, size = Size(size.width * share, size.height))
                    }
                } else {
                    Modifier
                },
            )
            .clickable(enabled = poll.canVote, role = Role.Button, onClick = onClick)
            .padding(horizontal = InlySpacing.xs, vertical = InlySpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OptionMark(shape = shape, selected = selected)
        InlyText(
            text = option.text,
            modifier = Modifier.weight(1f),
            style = InlyTheme.typography.footnote,
            maxLines = 3,
        )
        if (poll.showResults) {
            // Итог варианта: процент и отметка «моего» варианта.
            InlyText(
                text = percent,
                style = InlyTheme.typography.captionBold,
                color = if (selected) colors.accent else colors.textSecondary,
            )
        }
    }
}

/** Отметка варианта: выбранная залита акцентом, остальные — обводкой вторичного цвета. */
@Composable
private fun OptionMark(shape: Shape, selected: Boolean) {
    // Палитра темы: заливка выбранной отметки и цвет обводки.
    val colors = InlyTheme.colors
    Box(
        modifier = Modifier
            .size(InlySize.iconSmall)
            .clip(shape)
            .then(
                if (selected) {
                    Modifier.background(colors.accent)
                } else {
                    Modifier.border(InlySize.hairline, colors.textSecondary, shape)
                },
            ),
    )
}

/** Число голосов под вариантами; касание открывает список проголосовавших неанонимного опроса. */
@Composable
private fun VotesRow(row: ChatMessageRow, poll: ChatPollUi, polls: ChatPolls.Intents) {
    // Число голосов словами: «Пока нет голосов» или «3 голоса».
    val text = if (poll.votersCount == 0) {
        stringResource(R.string.chat_poll_no_votes)
    } else {
        pluralStringResource(R.plurals.chat_poll_votes, poll.votersCount, poll.votersCount)
    }
    // Имена видны только в неанонимном опросе с голосами (ADR-077 п.4).
    val canSeeVoters = !poll.anon && poll.votersCount > 0
    InlyHintText(
        text = text,
        modifier = Modifier
            .then(
                if (canSeeVoters) {
                    Modifier.clickable(role = Role.Button) { polls.voters(row) }
                } else {
                    Modifier
                },
            )
            .padding(vertical = InlySpacing.xxs),
        kind = InlyHintKind.META,
    )
}

@InlyPreviews
@Composable
private fun ChatPollCardPreview() {
    // Варианты с итогом: первый — мой выбор.
    val options = persistentListOf(
        ChatPollUi.Option(
            text = stringResource(R.string.chat_poll_option_hint, 1),
            count = 2,
            percent = 67,
            mine = true,
        ),
        ChatPollUi.Option(text = stringResource(R.string.chat_poll_option_hint, 2), count = 1, percent = 33),
    )
    InlyPreviewSurface {
        ChatPollCard(
            row = ChatPreviewData.incomingRow.copy(
                poll = ChatPollUi(
                    question = stringResource(R.string.chat_poll_question_hint),
                    options = options,
                    showResults = true,
                    votersCount = 3,
                    canVote = true,
                ),
            ),
            polls = ChatPolls.Intents(),
        )
    }
}
