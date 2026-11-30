/*
 * ContactHeader.kt
 * Inly Android · Общение · Контакт · Вид
 *
 * Что делает: шапка карточки контакта: аватар, имя и статус («Заблокирован», «был в сети»).
 * Зачем: ContactContent остаётся короче предела длины функции (detekt), а шапка превьюится отдельно.
 * Связи: рисует ContactContent; кит — InlyAvatar, InlyText, InlyHintText.
 */

package chat.inly.messenger.features.communication.contact.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import chat.inly.messenger.designsystem.components.content.InlyAvatar
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.contact.ContactUiState
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData

/** Шапка карточки по состоянию [state]. */
@Composable
internal fun ContactHeader(state: ContactUiState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        InlyAvatar(initials = state.initials, photo = state.photo, size = InlySize.avatarLarge)
        InlyText(text = state.title.resolve(), style = InlyTheme.typography.headline)
        state.status?.let { InlyHintText(text = it.resolve(), textAlign = TextAlign.Center) }
    }
}

@InlyPreviews
@Composable
private fun ContactHeaderPreview() {
    InlyPreviewSurface {
        ContactHeader(state = CommunicationPreviewData.contact)
    }
}
