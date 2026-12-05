/*
 * ChatsMessageResultsSection.kt
 * Inly Android · Общение · Чаты · Вид
 *
 * Что делает: карточка «Сообщения» под найденными чатами: имя собеседника и дата, ниже фрагмент текста в две строки;
 * касание открывает чат на этом сообщении.
 * Зачем: C-0045 — поиск по сообщениям во всех чатах из списка чатов (как на iOS).
 * Связи: рисует ChatsScreen; данные — ChatsUiState.messageResults; формат даты — ChatFormat.
 */

package chat.inly.messenger.features.communication.chats.views

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.presentation.ChatFormat
import chat.inly.messenger.features.communication.chats.MessageSearchResult
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.LocalDate
import java.time.ZoneId

/** Метка строки результата для UI-тестов: `search.message.<id>`, как `AccessibilityID` на iOS. */
private const val MESSAGE_TEST_TAG_PREFIX = "search.message."

/** Карточка «Сообщения» с найденными [results]; [onOpen] получает чат и сообщение. */
@Composable
internal fun ChatsMessageResultsSection(
    results: ImmutableList<MessageSearchResult>,
    onOpen: (contactId: String, messageId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    InlyCard(modifier = modifier, spacing = InlySpacing.xs) {
        InlyText(
            text = stringResource(R.string.chats_section_messages),
            style = InlyTheme.typography.bodyEmphasized,
        )
        results.forEach { result -> MessageResultRow(result = result, onOpen = onOpen) }
    }
}

/** Строка результата: имя жирным и дата справа, ниже фрагмент в две строки. */
@Composable
private fun MessageResultRow(result: MessageSearchResult, onOpen: (contactId: String, messageId: String) -> Unit) {
    // Палитра темы.
    val colors = InlyTheme.colors
    // Дата сообщения на языке телефона: «Сегодня», «Вчера» или «12 окт.».
    val day: UiText = ChatFormat.dayTitle(
        ChatFormat.day(result.createdAt, ZoneId.systemDefault()),
        LocalDate.now(ZoneId.systemDefault()),
        LocalLocale.current.platformLocale,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.contactRow)
            .clickable(role = Role.Button) { onOpen(result.contactId, result.id) }
            .testTag(MESSAGE_TEST_TAG_PREFIX + result.id)
            .padding(vertical = InlySpacing.xxs),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        ) {
            InlyText(
                text = result.title.resolve(),
                modifier = Modifier.weight(1f),
                style = InlyTheme.typography.bodyEmphasized,
                color = colors.textPrimary,
                maxLines = 1,
            )
            InlyText(text = day.resolve(), style = InlyTheme.typography.footnote, color = colors.textSecondary)
        }
        InlyText(
            text = result.snippet,
            style = InlyTheme.typography.footnote,
            color = colors.textSecondary,
            maxLines = 2,
        )
    }
}

@InlyPreviews
@Composable
private fun ChatsMessageResultsSectionPreview() {
    InlyPreviewSurface {
        ChatsMessageResultsSection(
            results = persistentListOf(
                MessageSearchResult("m1", "c1", UiText.Raw(NAME_ANNA), "Buy bread and milk", NOW),
                MessageSearchResult("m2", "c2", UiText.Raw(NAME_MAMA), "…bread arrives tomorrow", NOW - DAY),
            ),
            onOpen = { _, _ -> },
        )
    }
}

/** Имя образца «Anna». */
private const val NAME_ANNA = "Anna"

/** Имя образца «Mama». */
private const val NAME_MAMA = "Mama"

/** Время превью, секунды Unix. */
private const val NOW = 1_790_172_800L

/** Сутки, секунды. */
private const val DAY = 86_400L
