/*
 * ChatsSosButton.kt
 * Inly Android · Экраны · Чаты
 *
 * Что делает: кнопка SOS над списком чатов, обычным и простым (C-0117).
 * Зачем: в беде некогда искать пункт меню; сама кнопка ничего не отправляет, только открывает экран SOS.
 * Связи: ChatsScreen, SimpleChats; экран — SosScreen.
 */

package chat.inly.messenger.features.communication.chats.views

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.TestTags
import chat.inly.messenger.designsystem.components.buttons.InlyLargeButton
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.features.communication.chats.ChatsSos

/** Кнопка [sos]. */
@Composable
internal fun ChatsSosButton(sos: ChatsSos, modifier: Modifier = Modifier) {
    InlyLargeButton(
        title = stringResource(if (sos.isActive) R.string.sos_running else R.string.sos_title),
        label = stringResource(if (sos.isActive) R.string.sos_running else R.string.sos_open),
        icon = InlyIcon.ERROR_TRIANGLE,
        primary = sos.isActive,
        onClick = sos.onOpen,
        modifier = modifier.testTag(TestTags.SOS_OPEN),
    )
}

@InlyPreviews
@Composable
private fun ChatsSosButtonPreview() {
    InlyPreviewSurface { ChatsSosButton(ChatsSos(isActive = false, onOpen = {})) }
}
