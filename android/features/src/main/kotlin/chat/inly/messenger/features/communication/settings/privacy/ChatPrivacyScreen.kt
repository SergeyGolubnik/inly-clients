/*
 * ChatPrivacyScreen.kt
 * Inly Android · Настройки · Конфиденциальность в чатах · Экран
 *
 * Что делает: экран «Конфиденциальность в чатах»: переключатели «Прочитано» и «Был в сети», каждый с пояснением
 * простыми словами, и локальный «Превью ссылок» (C-0053); отказ сервера — строкой над ними.
 * Зачем: приватность сообщений меняется в приложении, в любой момент; выключение взаимное, это сказано в подсказке.
 * Превью ссылок строится на телефоне, поэтому переключатель работает и без ответа сервера.
 * Связи: ChatPrivacyViewModel; кит — InlySheetScaffold, InlyCard, InlySwitchRow, InlyStatusText; открывает AppRoot.
 * Аналог на iOS — ChatPrivacyScreen.swift.
 */

package chat.inly.messenger.features.communication.settings.privacy

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyStatusKind
import chat.inly.messenger.designsystem.components.text.InlyStatusText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.models.messages.AutoDownloadPolicy
import chat.inly.messenger.services.messages.ChatPreferences
import chat.inly.messenger.services.messages.ChatPrefs
import chat.inly.messenger.services.messages.MessagePrivacy
import chat.inly.messenger.services.messages.MessagePrivacyService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Экран «Конфиденциальность в чатах»; [onBack] закрывает его. */
@Composable
public fun ChatPrivacyScreen(viewModel: ChatPrivacyViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    // Состояние экрана; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.onAppear() }
    ChatPrivacyContent(
        state = state,
        onReadReceipts = viewModel::onReadReceipts,
        onLastSeen = viewModel::onLastSeen,
        onLinkPreviews = viewModel::onLinkPreviews,
        onBack = onBack,
        modifier = modifier,
    )
}

/** Экран без ViewModel: состояние [state] и лямбды намерений; превьюится отдельно. */
@Composable
internal fun ChatPrivacyContent(
    state: ChatPrivacyUiState,
    onReadReceipts: (Boolean) -> Unit,
    onLastSeen: (Boolean) -> Unit,
    onLinkPreviews: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlySheetScaffold(
        title = stringResource(R.string.communication_settings_privacy),
        modifier = modifier,
        closeTitle = stringResource(R.string.common_action_done),
        onClose = onBack,
    ) {
        state.error?.let { InlyStatusText(text = it.resolve(), kind = InlyStatusKind.WARNING) }
        InlyCard {
            InlySwitchRow(
                title = stringResource(R.string.communication_settings_readReceipts),
                checked = state.readReceipts,
                onCheckedChange = onReadReceipts,
                subtitle = stringResource(R.string.communication_settings_readReceiptsFooter),
                enabled = state.isReady,
            )
            InlySwitchRow(
                title = stringResource(R.string.communication_settings_lastSeen),
                checked = state.lastSeen,
                onCheckedChange = onLastSeen,
                subtitle = stringResource(R.string.communication_settings_lastSeenFooter),
                enabled = state.isReady,
            )
            // Превью ссылок — локальная настройка: работает и без ответа сервера.
            InlySwitchRow(
                title = stringResource(R.string.settings_link_previews),
                checked = state.linkPreviews,
                onCheckedChange = onLinkPreviews,
                subtitle = stringResource(R.string.settings_link_previews_hint),
            )
        }
    }
}

/** Настройки чатов для превью: значения по умолчанию, ничего не сохраняют. */
private val PREVIEW_CHAT_PREFS: ChatPreferences = object : ChatPreferences {
    override val prefs: StateFlow<ChatPrefs> = MutableStateFlow(ChatPrefs(isLoaded = true))

    override fun setDraft(contactId: String, text: String) = Unit

    override fun setPinnedMessage(contactId: String, messageId: String, pinned: Boolean) = Unit

    override fun clearPinnedMessages(contactId: String) = Unit

    override fun setPinnedChat(contactId: String, pinned: Boolean): Boolean = false

    override fun setArchivedChat(contactId: String, archived: Boolean) = Unit

    override fun setSimpleMode(enabled: Boolean) = Unit

    override fun setFavorite(contactId: String, favorite: Boolean) = Unit

    override fun setAutoDownload(policy: AutoDownloadPolicy) = Unit

    override fun setLinkPreviews(on: Boolean) = Unit

    override fun forget(contactId: String) = Unit
}

@InlyPreviews
@Composable
private fun ChatPrivacyScreenPreview() {
    InlyTheme {
        ChatPrivacyScreen(
            viewModel = viewModel {
                ChatPrivacyViewModel(
                    object : MessagePrivacyService {
                        override suspend fun load(): MessagePrivacy = MessagePrivacy()

                        override suspend fun update(readReceipts: Boolean?, lastSeen: Boolean?): MessagePrivacy =
                            MessagePrivacy(readReceipts ?: true, lastSeen ?: true)
                    },
                    PREVIEW_CHAT_PREFS,
                )
            },
            onBack = {},
        )
    }
}

@InlyPreviews
@Composable
private fun ChatPrivacyContentPreview() {
    InlyTheme {
        ChatPrivacyContent(
            state = ChatPrivacyUiState(isReady = true, lastSeen = false),
            onReadReceipts = {},
            onLastSeen = {},
            onLinkPreviews = {},
            onBack = {},
        )
    }
}

@InlyPreviews
@Composable
private fun ChatPrivacyContentFailedPreview() {
    InlyTheme {
        ChatPrivacyContent(
            state = ChatPrivacyUiState(error = UiText.Res(R.string.communication_settings_privacyFailed)),
            onReadReceipts = {},
            onLastSeen = {},
            onLinkPreviews = {},
            onBack = {},
        )
    }
}
