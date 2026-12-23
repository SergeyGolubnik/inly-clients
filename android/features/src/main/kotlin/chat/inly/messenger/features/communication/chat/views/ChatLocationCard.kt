/*
 * ChatLocationCard.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: карточка геопозиции в ленте: разовая точка или трансляция со сроком, свежестью и кнопками.
 * Зачем: карта в ленте не загружается сама: поставщик плиток узнаёт место только после нажатия (C-0118, ADR-106).
 * Связи: ChatBubbleItem, ChatGeo, ChatCards; общий вид — ChatCardFrame.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.buttons.InlyLargeButton
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.features.communication.chat.ChatGeo
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.chat.model.ChatLocationUi
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.features.communication.preview.ChatPreviewData

/**
 * Карточка геопозиции [place] строки [row].
 *
 * @param isSharing моя идущая трансляция: есть «Остановить».
 */
@Composable
internal fun ChatLocationCard(
    row: ChatMessageRow,
    place: ChatLocationUi,
    actions: ChatMessageActions,
    geo: ChatGeo.Intents,
    isSharing: Boolean,
    onMenu: () -> Unit,
) {
    val open = { if (place.hasPoint) geo.show(row.id) else onMenu() }
    ChatCardFrame(row = row, actions = actions, onClick = open, onMenu = onMenu) {
        ChatCardIcon(if (place.live) InlyIcon.LOCATION else InlyIcon.PLACES)
        InlyText(text = place.title.resolve(), style = InlyTheme.typography.sheetTitle)
        place.details.forEach {
            InlyText(text = it.resolve(), style = InlyTheme.typography.callout, color = InlyTheme.colors.textSecondary)
        }
        if (place.hasPoint) {
            InlyLargeButton(title = stringResource(R.string.chat_location_show), onClick = open)
        }
        if (isSharing) {
            InlyLargeButton(title = stringResource(R.string.chat_location_stop), onClick = geo.stop, primary = true)
        }
        ChatCardStatus(row, actions)
        MetaRow(row)
    }
}

@InlyPreviews
@Composable
private fun ChatLocationCardPreview() {
    InlyPreviewSurface {
        val row = ChatPreviewData.state.entries.filterIsInstance<ChatEntry.Message>().first().row
        val place = ChatLocationUi(
            live = true,
            ended = false,
            latitude = 0.0,
            longitude = 0.0,
            accuracy = null,
            at = 0,
            title = UiText.Res(R.string.chat_location_live),
            details = emptyList(),
        )
        ChatLocationCard(row, place, ChatMessageActions(), ChatGeo.Intents(), isSharing = true) {}
    }
}
